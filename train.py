"""
MedVision Smart - Entraînement d'UN modèle, sur UN dataset, avec UNE graine.

Exemple :
    python train.py --dataset busi --modele unet --graine 0

Ce que le script fait (identique pour tous les modèles) :
    1. lit le découpage officiel (splits.csv pour BUSI, splits_kvasir.csv pour Kvasir-SEG) ;
       le TEST n'est jamais chargé ici ;
    2. redimensionne en 256 x 256 (image : INTER_AREA, masque : INTER_NEAREST), masque binaire (> 127),
       image en 3 canaux normalisée avec la moyenne et l'écart-type d'ImageNet ;
    3. augmentation sur l'entraînement uniquement : miroir horizontal avec une probabilité de 0,5 ;
    4. Adam, perte BCE + Dice, arrêt anticipé sur le Dice de validation ;
    5. enregistre à chaque époque : perte d'entraînement, perte de validation, Dice et IoU de validation ;
    6. garde les poids de la meilleure époque et un résumé (temps, mémoire GPU maximale, paramètres, couches).

Sorties : runs/<dataset>/<modele>/graine<g>/
    historique.csv   une ligne par époque
    resume.json      configuration + meilleurs scores + coûts
    best.pth         poids de la meilleure époque (à mettre dans la Release GitHub, pas dans git)
"""
import argparse
import json
import os
import random
import time

import cv2
import numpy as np
import pandas as pd
import torch
import torch.nn as nn

from models import MODELES, LR_DEFAUT, creer_modele, complexite

# Découpages officiels (train / val / test), produits une fois pour toutes par les notebooks 01.
SPLITS = {"busi": "splits.csv", "kvasir": "splits_kvasir.csv"}
# Moyenne et écart-type des images ImageNet, canal par canal (R, V, B) : les encodeurs pré-entraînés
# ont appris sur des images normalisées ainsi, on doit donc normaliser nos images de la même façon.
MOYENNE = np.array([0.485, 0.456, 0.406], dtype=np.float32)
ECART = np.array([0.229, 0.224, 0.225], dtype=np.float32)
# Les masques JPEG de Kvasir-SEG contiennent des gris intermédiaires (compression) : > 127 = lésion.
SEUIL_MASQUE = 127


# ------------------------------------------------------------------ données
def lire_paire(ligne, taille):
    """Image RGB uint8 (taille, taille, 3) et masque binaire uint8 (taille, taille)."""
    # OpenCV lit en BGR ; on repasse en RGB, l'ordre attendu par les encodeurs ImageNet.
    # IMREAD_COLOR donne 3 canaux même pour BUSI (gris) : le gris est recopié sur R, V et B.
    img = cv2.cvtColor(cv2.imread(ligne["image_path"], cv2.IMREAD_COLOR), cv2.COLOR_BGR2RGB)
    masque = None
    for chemin in str(ligne["mask_paths"]).split(";"):       # BUSI : plusieurs masques possibles -> OU logique
        m = cv2.imread(chemin, cv2.IMREAD_GRAYSCALE) > SEUIL_MASQUE
        masque = m if masque is None else (masque | m)
    # INTER_AREA : moyenne des pixels, la meilleure interpolation pour réduire une image.
    img = cv2.resize(img, (taille, taille), interpolation=cv2.INTER_AREA)
    # INTER_NEAREST pour le masque : aucune valeur intermédiaire n'est créée, il reste binaire (0 ou 1).
    masque = cv2.resize(masque.astype(np.uint8), (taille, taille), interpolation=cv2.INTER_NEAREST)
    return img, masque


def charger_partition(dataset, split, taille, limite=None):
    df = pd.read_csv(SPLITS[dataset])
    # Garde-fou : le test n'est jamais lu ici, il ne peut donc pas influencer l'entraînement ni les réglages.
    assert split in ("train", "val"), "le test n'est jamais chargé pendant l'entraînement"
    df = df[df["split"] == split].reset_index(drop=True)
    if limite:
        df = df.head(limite)                       # test rapide sur quelques images
    paires = [lire_paire(l, taille) for _, l in df.iterrows()]
    X = np.stack([p[0] for p in paires])          # uint8, (N, H, W, 3)
    Y = np.stack([p[1] for p in paires])          # uint8, (N, H, W)
    return X, Y


def vers_tenseur(X, Y, device):
    """uint8 -> float normalisé ImageNet, au format (N, 3, H, W) et (N, 1, H, W)."""
    x = (X.astype(np.float32) / 255.0 - MOYENNE) / ECART       # pixels dans [0, 1], puis normalisation ImageNet
    # PyTorch attend (N, canaux, H, W) alors que les images sont stockées en (N, H, W, canaux).
    x = torch.from_numpy(x).permute(0, 3, 1, 2).contiguous().to(device)
    y = torch.from_numpy(Y.astype(np.float32))[:, None].to(device)   # ajoute l'axe du canal : (N, 1, H, W)
    return x, y


def miroir_aleatoire(x, y):
    # Augmentation : une image sur deux est retournée gauche-droite, avec SON masque (sinon ils ne
    # correspondraient plus). Une lésion reste une lésion vue dans un miroir : on double la variété des données.
    flip = torch.rand(x.shape[0], device=x.device) < 0.5
    x[flip] = x[flip].flip(-1)
    y[flip] = y[flip].flip(-1)                     # -1 = dernier axe = largeur
    return x, y


# ------------------------------------------------------------------ pertes et métriques
# Entropie croisée binaire, pixel par pixel. « WithLogits » : elle applique elle-même la sigmoïde,
# ce qui est plus stable numériquement que sigmoïde puis log.
_bce = nn.BCEWithLogitsLoss()


def perte_dice(logits, cible, eps=1.0):
    # Perte Dice « douce » : calculée sur les probabilités (pas sur le masque seuillé) pour rester dérivable.
    # Elle mesure directement le recouvrement, donc ne se laisse pas dominer par le fond, très majoritaire.
    # eps évite une division par zéro sur une image saine dont le masque est vide.
    p = torch.sigmoid(logits)                      # logits -> probabilités dans [0, 1]
    inter = (p * cible).sum(dim=(1, 2, 3))         # somme par image (axes canal, hauteur, largeur)
    union = p.sum(dim=(1, 2, 3)) + cible.sum(dim=(1, 2, 3))
    return 1 - ((2 * inter + eps) / (union + eps)).mean()   # 1 - Dice moyen du lot : à minimiser


# BCE + Dice : la BCE donne des gradients stables pixel par pixel, le Dice corrige le déséquilibre lésion / fond.
PERTES = {"bce_dice": lambda l, c: _bce(l, c) + perte_dice(l, c), "dice": perte_dice}


def dice_iou(pred, verite):
    """Dice et IoU d'une image (tableaux booléens). Masque réel vide : 1 si rien n'est prédit, 0 sinon."""
    vp = np.logical_and(pred, verite).sum()        # vrais positifs : pixels de lésion bien trouvés
    fp = np.logical_and(pred, ~verite).sum()       # faux positifs : fond colorié à tort
    fn = np.logical_and(~pred, verite).sum()       # faux négatifs : lésion manquée
    if verite.sum() == 0:
        # Image saine (BUSI « normal ») : le Dice n'est pas défini ; on compte 1 si le modèle ne prédit rien,
        # 0 s'il déclenche une fausse alerte.
        ok = float(pred.sum() == 0)
        return ok, ok
    return 2 * vp / (2 * vp + fp + fn), vp / (vp + fp + fn)


# ------------------------------------------------------------------ entraînement
def fixer_graine(graine):
    # Fixe tous les générateurs aléatoires : même graine = même initialisation, même ordre des images,
    # mêmes miroirs. Les 5 graines (0 à 4) mesurent la variabilité due à ce hasard.
    random.seed(graine)
    np.random.seed(graine)
    torch.manual_seed(graine)
    torch.cuda.manual_seed_all(graine)
    torch.backends.cudnn.deterministic = True     # calculs GPU reproductibles (un peu plus lents)
    torch.backends.cudnn.benchmark = False


def entrainer(dataset, modele, graine, lr=None, perte="bce_dice", epoques=60, patience=10, batch=8,
              taille=256, sortie="runs", limite=None, pretrained=True, donnees=None, verbeux=True):
    lr = lr if lr is not None else LR_DEFAUT[modele]   # taux d'apprentissage choisi sur la validation
    dossier = os.path.join(sortie, dataset, modele, f"graine{graine}")
    os.makedirs(dossier, exist_ok=True)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    fixer_graine(graine)

    if donnees is None:
        donnees = {s: charger_partition(dataset, s, taille, limite) for s in ("train", "val")}
    Xtr, Ytr = donnees["train"]
    Xva, Yva = donnees["val"]
    x_val, y_val = vers_tenseur(Xva, Yva, device)  # la validation tient en mémoire : convertie une seule fois

    net = creer_modele(modele, pretrained=pretrained).to(device)
    # Adam : descente de gradient avec un pas adapté à chaque paramètre ; robuste et peu sensible aux réglages.
    opt = torch.optim.Adam(net.parameters(), lr=lr)
    f_perte = PERTES[perte]
    if device.type == "cuda":
        torch.cuda.reset_peak_memory_stats()       # pour mesurer la mémoire GPU maximale de CET entraînement

    # meilleur = meilleur Dice de validation vu ; sans_progres = époques écoulées depuis (arrêt anticipé).
    historique, meilleur, meilleure_ep, sans_progres = [], -1.0, 0, 0
    debut = time.time()
    for ep in range(1, epoques + 1):
        t0 = time.time()
        # ---- phase d'entraînement
        net.train()                                 # active le dropout et la mise à jour de la BatchNorm
        ordre = np.random.permutation(len(Xtr))     # nouvel ordre des images à chaque époque
        pertes = []
        # Lots de 8 images ; le dernier lot incomplet est ignoré (« drop_last ») : un lot d'une seule image fait
        # planter la BatchNorm du module ASPP de DeepLabV3+. L'ordre changeant, ce ne sont jamais les mêmes images.
        for k in range(0, len(ordre) - batch + 1, batch):
            idx = ordre[k:k + batch]
            x, y = miroir_aleatoire(*vers_tenseur(Xtr[idx], Ytr[idx], device))
            opt.zero_grad()                         # remet à zéro les gradients du lot précédent
            l = f_perte(net(x), y)                  # propagation avant + calcul de la perte
            l.backward()                            # rétropropagation : gradient de la perte pour chaque poids
            opt.step()                              # mise à jour des poids
            pertes.append(l.item())

        # ---- phase de validation (aucune mise à jour des poids)
        net.eval()                                  # BatchNorm figée, dropout désactivé
        pv, dices, ious = [], [], []
        with torch.no_grad():                       # pas de calcul de gradient : plus rapide, moins de mémoire
            for k in range(0, len(x_val), batch):
                logits = net(x_val[k:k + batch])
                pv.append(f_perte(logits, y_val[k:k + batch]).item() * len(logits))
                preds = (torch.sigmoid(logits) > 0.5)[:, 0].cpu().numpy()   # seuil 0,5 : probabilité -> masque binaire
                for p, v in zip(preds, Yva[k:k + batch].astype(bool)):
                    d, i = dice_iou(p, v)
                    dices.append(d)
                    ious.append(i)
        ligne = {"epoque": ep, "perte_train": float(np.mean(pertes)), "perte_val": float(sum(pv) / len(x_val)),
                 "dice_val": float(np.mean(dices)), "iou_val": float(np.mean(ious)),
                 "duree_s": round(time.time() - t0, 2)}
        historique.append(ligne)
        if verbeux:
            print(f"[{dataset}|{modele}|g{graine}] ép {ep:3d} | perte train {ligne['perte_train']:.3f} "
                  f"| perte val {ligne['perte_val']:.3f} | Dice val {ligne['dice_val']:.3f} "
                  f"| IoU val {ligne['iou_val']:.3f} | {ligne['duree_s']:.0f} s", flush=True)

        # Arrêt anticipé : on garde les poids de la meilleure époque (Dice de validation) et on s'arrête après
        # « patience » époques sans amélioration, pour éviter le sur-apprentissage.
        if ligne["dice_val"] > meilleur:
            meilleur, meilleure_ep, sans_progres = ligne["dice_val"], ep, 0
            torch.save({k: v.detach().cpu() for k, v in net.state_dict().items()}, os.path.join(dossier, "best.pth"))
        else:
            sans_progres += 1
            if sans_progres >= patience:
                break

    duree = time.time() - debut
    pd.DataFrame(historique).to_csv(os.path.join(dossier, "historique.csv"), index=False)
    best = historique[meilleure_ep - 1]             # scores de l'époque conservée
    # Résumé de l'entraînement : configuration complète + scores + coûts, lu par les notebooks 04 et 05.
    import segmentation_models_pytorch as smp
    resume = {
        "dataset": dataset, "modele": modele, "graine": graine, "lr": lr, "perte": perte, "batch": batch,
        "taille": taille, "optimiseur": "Adam", "epoques_max": epoques, "patience": patience,
        "augmentation": "miroir horizontal p=0.5 (train uniquement)",
        "normalisation": "pixels/255 puis moyenne/écart-type ImageNet",
        "encodeur_pretraine": bool(pretrained) and modele != "cnn_simple",
        "meilleure_epoque": meilleure_ep, "epoques_effectuees": len(historique),
        "dice_val": best["dice_val"], "iou_val": best["iou_val"], "perte_val": best["perte_val"],
        "temps_entrainement_s": round(duree, 1),
        "memoire_gpu_max_mo": round(torch.cuda.max_memory_allocated() / 2**20, 1) if device.type == "cuda" else None,
        **complexite(net),
        "device": torch.cuda.get_device_name(0) if device.type == "cuda" else "cpu",
        "versions": {"torch": torch.__version__, "smp": smp.__version__},
        "n_train": int(len(Xtr)), "n_val": int(len(Xva)),
    }
    with open(os.path.join(dossier, "resume.json"), "w", encoding="utf-8") as f:
        json.dump(resume, f, indent=2, ensure_ascii=False)
    del net, opt                                    # libère la mémoire GPU avant l'entraînement suivant
    if device.type == "cuda":
        torch.cuda.empty_cache()
    return resume


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description="Entraîne un modèle de segmentation (MedVision Smart).")
    ap.add_argument("--dataset", choices=list(SPLITS), required=True)
    ap.add_argument("--modele", choices=MODELES, required=True)
    ap.add_argument("--graine", type=int, default=0)
    ap.add_argument("--lr", type=float, default=None, help="par défaut : LR_DEFAUT du modèle")
    ap.add_argument("--perte", choices=list(PERTES), default="bce_dice")
    ap.add_argument("--epoques", type=int, default=60)
    ap.add_argument("--patience", type=int, default=10)
    ap.add_argument("--batch", type=int, default=8)
    ap.add_argument("--taille", type=int, default=256)
    ap.add_argument("--sortie", default="runs")
    ap.add_argument("--limite", type=int, default=None, help="n'utiliser que N images (test rapide)")
    ap.add_argument("--sans-pretrain", action="store_true", help="poids aléatoires (test rapide hors ligne)")
    a = ap.parse_args()
    r = entrainer(a.dataset, a.modele, a.graine, a.lr, a.perte, a.epoques, a.patience, a.batch, a.taille,
                  a.sortie, a.limite, not a.sans_pretrain)
    print(json.dumps(r, indent=2, ensure_ascii=False))
