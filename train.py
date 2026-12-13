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
    4. Adam (AdamW si weight decay), perte BCE + Dice par défaut, arrêt anticipé sur le Dice de validation ;
    5. enregistre à chaque époque : perte d'entraînement, perte de validation, Dice et IoU de validation ;
    6. garde les poids de la meilleure époque et un résumé (temps, mémoire GPU maximale, paramètres, couches) ;
    7. réévalue la meilleure époque sur la validation : Dice des lésions, lésions manquées, fausses alertes.

Réglages ajoutés après les remarques (valeurs par défaut = protocole v2, résultats identiques) :
    --weight-decay, --scheduler (aucun | cosine | plateau), --dropout (avant la couche de sortie),
    --lr-encodeur (facteur appliqué au learning rate de l'encodeur pré-entraîné : 1 = même pas, 0.1 = fine-tuning doux),
    --perte bce_tversky | bce_tversky_contour | bce_dice_contour avec --beta-tversky et --lambda-contour.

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


def perte_tversky(logits, cible, beta=0.7, eps=1.0):
    # Indice de Tversky : comme le Dice, mais les faux négatifs (lésion manquée) pèsent beta et les faux positifs
    # pèsent alpha = 1 - beta. beta > 0,5 pénalise davantage les lésions manquées ; beta = 0,5 redonne le Dice.
    p = torch.sigmoid(logits)
    vp = (p * cible).sum(dim=(1, 2, 3))
    fp = (p * (1 - cible)).sum(dim=(1, 2, 3))
    fn = ((1 - p) * cible).sum(dim=(1, 2, 3))
    return 1 - ((vp + eps) / (vp + (1 - beta) * fp + beta * fn + eps)).mean()


def bande_contour(cible, largeur=3):
    # Bande autour du contour de la lésion : dilatation moins érosion du masque (max-pooling).
    # Une image saine donne une bande vide.
    pad = largeur // 2
    dil = torch.nn.functional.max_pool2d(cible, largeur, stride=1, padding=pad)
    ero = -torch.nn.functional.max_pool2d(-cible, largeur, stride=1, padding=pad)
    return (dil - ero).clamp(0, 1)


def perte_contour(logits, cible, largeur=3, eps=1.0):
    # Entropie croisée calculée uniquement sur la bande du contour : force le modèle à placer correctement la
    # frontière, là où se concentrent les erreurs de segmentation.
    bande = bande_contour(cible, largeur)
    bce = torch.nn.functional.binary_cross_entropy_with_logits(logits, cible, reduction="none")
    return (bce * bande).sum() / (bande.sum() + eps)


def faire_perte(nom, beta=0.7, lam=0.5):
    """Fonction de perte à partir de son nom (les paramètres sont fixés ici une fois pour toutes)."""
    pertes = {
        # BCE + Dice : la BCE donne des gradients stables pixel par pixel, le Dice corrige le déséquilibre lésion / fond.
        "bce_dice": lambda l, c: _bce(l, c) + perte_dice(l, c),
        "dice": perte_dice,
        "bce_tversky": lambda l, c: _bce(l, c) + perte_tversky(l, c, beta),
        "bce_tversky_contour": lambda l, c: _bce(l, c) + perte_tversky(l, c, beta) + lam * perte_contour(l, c),
        "bce_dice_contour": lambda l, c: _bce(l, c) + perte_dice(l, c) + lam * perte_contour(l, c),
    }
    return pertes[nom]


NOMS_PERTES = ["bce_dice", "dice", "bce_tversky", "bce_tversky_contour", "bce_dice_contour"]
PERTES = {n: faire_perte(n) for n in NOMS_PERTES}   # compatibilité : PERTES["bce_dice"] reste utilisable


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


def detail_validation(net, x_val, Yva, batch=8, seuil=0.5):
    """Réévalue un réseau sur la validation : Dice global, Dice des seules images avec lésion,
    lésions manquées (aucun pixel de la lésion trouvé) et fausses alertes (pixels prédits sur une image saine)."""
    net.eval()
    dices, d_les, manquees, n_les, fa, n_saines = [], [], 0, 0, 0, 0
    with torch.no_grad():
        for k in range(0, len(x_val), batch):
            preds = (torch.sigmoid(net(x_val[k:k + batch])) > seuil)[:, 0].cpu().numpy()
            for p, v in zip(preds, Yva[k:k + batch].astype(bool)):
                d, _ = dice_iou(p, v)
                dices.append(d)
                if v.any():
                    n_les += 1
                    d_les.append(d)
                    manquees += int(not np.logical_and(p, v).any())
                else:
                    n_saines += 1
                    fa += int(p.any())
    return {"dice_val": float(np.mean(dices)), "dice_lesions_val": float(np.mean(d_les)) if d_les else None,
            "lesions_manquees_val": manquees, "n_lesions_val": n_les,
            "fausses_alertes_val": fa, "n_saines_val": n_saines}


# ------------------------------------------------------------------ construction du réseau
def ajouter_dropout(net, p):
    """Ajoute un Dropout2d juste avant la couche de sortie (même endroit pour tous les modèles)."""
    if not p:
        return net
    for nom in ("segmentation_head", "tete", "sortie"):
        if hasattr(net, nom):
            setattr(net, nom, nn.Sequential(nn.Dropout2d(p), getattr(net, nom)))
            return net
    raise ValueError("couche de sortie introuvable pour le dropout")


def construire_reseau(modele, pretrained=True, dropout=0.0):
    """Réseau prêt à entraîner ou à recharger : même construction à l'entraînement et à l'évaluation."""
    return ajouter_dropout(creer_modele(modele, pretrained=pretrained), dropout)


def groupes_parametres(net, lr, lr_encodeur):
    """Learning rate de l'encodeur = lr x lr_encodeur (fine-tuning plus doux si < 1) ; reste du réseau : lr."""
    if lr_encodeur == 1.0 or not hasattr(net, "encoder"):
        return [{"params": net.parameters(), "lr": lr}]
    enc = set(id(p) for p in net.encoder.parameters())
    return [{"params": [p for p in net.parameters() if id(p) in enc], "lr": lr * lr_encodeur},
            {"params": [p for p in net.parameters() if id(p) not in enc], "lr": lr}]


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
              taille=256, sortie="runs", limite=None, pretrained=True, donnees=None, verbeux=True,
              weight_decay=0.0, scheduler="aucun", dropout=0.0, lr_encodeur=1.0, beta_tversky=0.7,
              lambda_contour=0.5, variante=None):
    lr = lr if lr is not None else LR_DEFAUT[modele]   # taux d'apprentissage choisi sur la validation
    # variante : sous-dossier optionnel (recherche d'hyperparamètres, étude des pertes)
    parties = [sortie, dataset, modele] + ([variante] if variante else []) + [f"graine{graine}"]
    dossier = os.path.join(*parties)
    os.makedirs(dossier, exist_ok=True)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    fixer_graine(graine)

    if donnees is None:
        donnees = {s: charger_partition(dataset, s, taille, limite) for s in ("train", "val")}
    Xtr, Ytr = donnees["train"]
    Xva, Yva = donnees["val"]
    x_val, y_val = vers_tenseur(Xva, Yva, device)  # la validation tient en mémoire : convertie une seule fois

    net = construire_reseau(modele, pretrained=pretrained, dropout=dropout).to(device)
    # Adam : descente de gradient avec un pas adapté à chaque paramètre ; robuste et peu sensible aux réglages.
    # Avec un weight decay, AdamW applique la décroissance des poids séparément (weight_decay=0 : identique à Adam).
    groupes = groupes_parametres(net, lr, lr_encodeur)
    opt = torch.optim.AdamW(groupes, lr=lr, weight_decay=weight_decay) if weight_decay else torch.optim.Adam(groupes, lr=lr)
    if scheduler == "cosine":       # le learning rate décroît en cosinus jusqu'à la dernière époque
        sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=epoques)
    elif scheduler == "plateau":    # divisé par 2 après 4 époques sans progrès du Dice de validation
        sched = torch.optim.lr_scheduler.ReduceLROnPlateau(opt, mode="max", factor=0.5, patience=4)
    else:
        sched = None
    f_perte = faire_perte(perte, beta_tversky, lambda_contour)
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
        if scheduler == "cosine":
            sched.step()
        elif scheduler == "plateau":
            sched.step(ligne["dice_val"])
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
    # Réévaluation de la meilleure époque sur la validation (lésions manquées, fausses alertes) :
    # sert à choisir les réglages avec un plafond de fausses alertes, sans jamais regarder le test.
    net.load_state_dict(torch.load(os.path.join(dossier, "best.pth"), map_location=device))
    detail = detail_validation(net, x_val, Yva, batch)
    best = historique[meilleure_ep - 1]             # scores de l'époque conservée
    # Résumé de l'entraînement : configuration complète + scores + coûts, lu par les notebooks 04 et 05.
    import segmentation_models_pytorch as smp
    resume = {
        "dataset": dataset, "modele": modele, "graine": graine, "lr": lr, "perte": perte, "batch": batch,
        "variante": variante, "weight_decay": weight_decay, "scheduler": scheduler, "dropout": dropout,
        "lr_encodeur": lr_encodeur, "beta_tversky": beta_tversky if "tversky" in perte else None,
        "lambda_contour": lambda_contour if "contour" in perte else None,
        "taille": taille, "optimiseur": "AdamW" if weight_decay else "Adam", "epoques_max": epoques, "patience": patience,
        "augmentation": "miroir horizontal p=0.5 (train uniquement)",
        "normalisation": "pixels/255 puis moyenne/écart-type ImageNet",
        "encodeur_pretraine": bool(pretrained) and modele != "cnn_simple",
        "meilleure_epoque": meilleure_ep, "epoques_effectuees": len(historique),
        "dice_val": best["dice_val"], "iou_val": best["iou_val"], "perte_val": best["perte_val"],
        **{k: v for k, v in detail.items() if k != "dice_val"},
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
    ap.add_argument("--perte", choices=NOMS_PERTES, default="bce_dice")
    ap.add_argument("--weight-decay", type=float, default=0.0)
    ap.add_argument("--scheduler", choices=["aucun", "cosine", "plateau"], default="aucun")
    ap.add_argument("--dropout", type=float, default=0.0)
    ap.add_argument("--lr-encodeur", type=float, default=1.0)
    ap.add_argument("--beta-tversky", type=float, default=0.7)
    ap.add_argument("--lambda-contour", type=float, default=0.5)
    ap.add_argument("--epoques", type=int, default=60)
    ap.add_argument("--patience", type=int, default=10)
    ap.add_argument("--batch", type=int, default=8)
    ap.add_argument("--taille", type=int, default=256)
    ap.add_argument("--sortie", default="runs")
    ap.add_argument("--limite", type=int, default=None, help="n'utiliser que N images (test rapide)")
    ap.add_argument("--sans-pretrain", action="store_true", help="poids aléatoires (test rapide hors ligne)")
    a = ap.parse_args()
    r = entrainer(a.dataset, a.modele, a.graine, a.lr, a.perte, a.epoques, a.patience, a.batch, a.taille,
                  a.sortie, a.limite, not a.sans_pretrain, weight_decay=a.weight_decay, scheduler=a.scheduler,
                  dropout=a.dropout, lr_encodeur=a.lr_encodeur, beta_tversky=a.beta_tversky,
                  lambda_contour=a.lambda_contour)
    print(json.dumps(r, indent=2, ensure_ascii=False))
