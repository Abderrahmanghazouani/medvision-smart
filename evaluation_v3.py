"""
MedVision Smart - Évaluation v3 (remarques de la partie deep learning).

    python evaluation_v3.py                                   # les 60 modèles v2 (dossier runs/)
    python evaluation_v3.py --runs runs_v3 --tag v3           # après la recherche d'hyperparamètres
    python evaluation_v3.py --runs runs_pertes --tag pertes   # contribution (pertes Tversky et contours)

Pour chaque modèle entraîné (best.pth + resume.json) :
    1. CALIBRATION DU SEUIL SUR LA VALIDATION : le seuil qui transforme la probabilité en masque est choisi
       dans {0.10, 0.15, ..., 0.90} ; critère : meilleur Dice des images avec lésion, sous un plafond de
       fausses alertes fixé avant le test (au plus 20 % des images saines de validation ; Kvasir-SEG n'a pas
       d'image saine : seul le Dice compte). Le test n'intervient jamais dans ce choix.
    2. TEST, À LA RÉSOLUTION D'ORIGINE : la carte de probabilité 256 x 256 est ramenée à la taille de l'image
       (interpolation bilinéaire) avant le seuillage ; les mesures sont donc faites sur le masque original.
       Deux seuils sont évalués : 0,5 (protocole v2) et le seuil calibré.
       Mesures par image : Dice, IoU, précision, rappel, HD95, ASSD (distance moyenne de surface),
       lésion manquée, fausse alerte, prédiction vide.
    3. LATENCE (une graine par modèle) : lot de 1, 20 passages d'échauffement, 100 passages mesurés avec
       synchronisation GPU ; p50, p95 et moyenne, aux tailles 256, 384 et 512.

Conventions pour les masques vides :
    - image saine (masque réel vide) : Dice = IoU = 1 si rien n'est prédit, 0 sinon (fausse alerte) ;
      HD95 et ASSD non définis (NaN) : les images saines sont jugées par le taux de fausses alertes ;
    - lésion et prédiction vide : Dice = IoU = rappel = 0, lésion manquée ; HD95 = ASSD = diagonale de l'image
      (pire distance possible) ;
    - lésion manquée = aucun pixel de la lésion n'est prédit ; fausse alerte = au moins un pixel prédit
      sur une image saine.

Sorties (outputs/v4/) :
    <tag>_par_image.csv    une ligne par (modèle, graine, image, seuil)
    <tag>_seuils.csv       seuil retenu par modèle et graine, avec les scores de validation
    <tag>_latence.csv      latence p50 / p95 / moyenne par modèle et par taille d'entrée
"""
import argparse
import glob
import json
import os
import time

import cv2
import numpy as np
import pandas as pd
import torch
from scipy import ndimage

from train import SPLITS, SEUIL_MASQUE, MOYENNE, ECART, charger_partition, vers_tenseur, construire_reseau

SEUILS = np.round(np.arange(0.10, 0.91, 0.05), 2)
PLAFOND_FA = 0.20


# ------------------------------------------------------------------ données de test (résolution d'origine)
def charger_test(dataset, taille=256, graines_taille=None):
    df = pd.read_csv(SPLITS[dataset])
    # catégorie de taille : BUSI -> tertiles de la surface relative des lésions de l'ENTRAÎNEMENT
    if "taille_cat" not in df.columns:
        les = df[(df["split"] == "train") & (df["ratio_tumeur"] > 0)]["ratio_tumeur"]
        q1, q2 = les.quantile([1 / 3, 2 / 3])
        df["taille_cat"] = np.where(df["ratio_tumeur"] <= 0, "aucune",
                                    np.where(df["ratio_tumeur"] <= q1, "petite",
                                             np.where(df["ratio_tumeur"] <= q2, "moyenne", "grande")))
    df = df[df["split"] == "test"].reset_index(drop=True)
    X, M = [], []
    for _, l in df.iterrows():
        img = cv2.cvtColor(cv2.imread(l["image_path"], cv2.IMREAD_COLOR), cv2.COLOR_BGR2RGB)
        m = None
        for c in str(l["mask_paths"]).split(";"):
            mm = cv2.imread(c, cv2.IMREAD_GRAYSCALE) > SEUIL_MASQUE   # union des masques multiples
            m = mm if m is None else (m | mm)
        X.append(cv2.resize(img, (taille, taille), interpolation=cv2.INTER_AREA))
        M.append(m)
    return df, np.stack(X), M


# ------------------------------------------------------------------ mesures
def surface(m):
    return m & ~ndimage.binary_erosion(m)


def distances(pred, verite):
    """HD95 et ASSD (pixels de l'image d'origine) entre les contours de deux masques non vides."""
    sp, sv = surface(pred), surface(verite)
    dv = ndimage.distance_transform_edt(~sv)        # distance de chaque pixel au contour réel
    dp = ndimage.distance_transform_edt(~sp)        # distance de chaque pixel au contour prédit
    d = np.concatenate([dv[sp], dp[sv]])
    return float(np.percentile(d, 95)), float(d.mean())


def mesures(pred, verite):
    vp = np.logical_and(pred, verite).sum()
    fp = np.logical_and(pred, ~verite).sum()
    fn = np.logical_and(~pred, verite).sum()
    vide = not pred.any()
    if not verite.any():                               # image saine
        ok = float(vide)
        return dict(dice=ok, iou=ok, precision=np.nan, rappel=np.nan, hd95=np.nan, assd=np.nan,
                    manquee=np.nan, fausse_alerte=float(not vide), pred_vide=float(vide))
    if vide:                                           # lésion entièrement manquée
        diag = float(np.hypot(*verite.shape))
        return dict(dice=0.0, iou=0.0, precision=np.nan, rappel=0.0, hd95=diag, assd=diag,
                    manquee=1.0, fausse_alerte=np.nan, pred_vide=1.0)
    hd95, assd = distances(pred, verite)
    return dict(dice=2 * vp / (2 * vp + fp + fn), iou=vp / (vp + fp + fn), precision=vp / (vp + fp),
                rappel=vp / (vp + fn), hd95=hd95, assd=assd, manquee=float(vp == 0), fausse_alerte=np.nan,
                pred_vide=0.0)


# ------------------------------------------------------------------ inférence
@torch.no_grad()
def probabilites(net, X, device, batch=8):
    net.eval()
    sorties = []
    for k in range(0, len(X), batch):
        x, _ = vers_tenseur(X[k:k + batch], np.zeros(X[k:k + batch].shape[:3], np.uint8), device)
        sorties.append(torch.sigmoid(net(x))[:, 0].float().cpu().numpy())
    return np.concatenate(sorties)                    # (N, 256, 256) dans [0, 1]


def calibrer(P_val, Y_val):
    """Seuil au meilleur Dice des lésions de validation, sous le plafond de fausses alertes."""
    lignes = []
    les = [i for i in range(len(Y_val)) if Y_val[i].any()]
    saines = [i for i in range(len(Y_val)) if not Y_val[i].any()]
    for s in SEUILS:
        d = []
        for i in les:
            p, v = P_val[i] > s, Y_val[i].astype(bool)
            vp = np.logical_and(p, v).sum()
            d.append(2 * vp / (p.sum() + v.sum()))
        fa = np.mean([(P_val[i] > s).any() for i in saines]) if saines else 0.0
        lignes.append({"seuil": float(s), "dice_lesions_val": float(np.mean(d)), "taux_fa_val": float(fa)})
    t = pd.DataFrame(lignes)
    ok = t[t["taux_fa_val"] <= PLAFOND_FA]
    choix = ok.loc[ok["dice_lesions_val"].idxmax()] if len(ok) else t.loc[t["taux_fa_val"].idxmin()]
    ref = t[np.isclose(t["seuil"], 0.5)].iloc[0]
    return float(choix["seuil"]), choix, ref


def latence(net, device, taille, n_chauffe=20, n_mesures=100):
    net.eval()
    x = torch.randn(1, 3, taille, taille, device=device)
    temps = []
    with torch.no_grad():
        for k in range(n_chauffe + n_mesures):
            if device.type == "cuda":
                torch.cuda.synchronize()
            t0 = time.perf_counter()
            net(x)
            if device.type == "cuda":
                torch.cuda.synchronize()
            if k >= n_chauffe:
                temps.append((time.perf_counter() - t0) * 1000)
    return float(np.percentile(temps, 50)), float(np.percentile(temps, 95)), float(np.mean(temps))


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--runs", default="runs")
    ap.add_argument("--tag", default="v2")
    ap.add_argument("--datasets", nargs="+", default=list(SPLITS))
    ap.add_argument("--sortie", default=os.path.join("outputs", "v4"))
    ap.add_argument("--tailles-latence", nargs="+", type=int, default=[256, 384, 512])
    ap.add_argument("--sans-latence", action="store_true")
    a = ap.parse_args()
    os.makedirs(os.path.join(a.sortie, a.tag), exist_ok=True)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print("Matériel :", torch.cuda.get_device_name(0) if device.type == "cuda" else "CPU", flush=True)

    seuils, lat = [], []
    for ds in a.datasets:
        runs = sorted(glob.glob(os.path.join(a.runs, ds, "**", "best.pth"), recursive=True))
        if not runs:
            continue
        print(f"\n=== {ds} : {len(runs)} modèles ===", flush=True)
        Xva, Yva = charger_partition(ds, "val", 256)
        df_test, Xte, Mte = charger_test(ds)
        deja_latence = set()
        for chemin in runs:
            dossier = os.path.dirname(chemin)
            r = json.load(open(os.path.join(dossier, "resume.json"), encoding="utf-8"))
            nom = f"{ds}_{r['modele']}_{r.get('variante') or 'base'}_g{r['graine']}"
            partiel = os.path.join(a.sortie, a.tag, nom + ".csv")
            net = construire_reseau(r["modele"], pretrained=False, dropout=r.get("dropout") or 0.0).to(device)
            net.load_state_dict(torch.load(chemin, map_location=device))

            if not os.path.exists(partiel):
                t0 = time.time()
                s_cal, choix, ref = calibrer(probabilites(net, Xva, device), Yva)
                P = probabilites(net, Xte, device)
                lignes = []
                for i, l in df_test.iterrows():
                    v = Mte[i]
                    prob = cv2.resize(P[i], (v.shape[1], v.shape[0]), interpolation=cv2.INTER_LINEAR)
                    for etiquette, s in (("0.5", 0.5), ("calibre", s_cal)):
                        lignes.append({"dataset": ds, "modele": r["modele"], "variante": r.get("variante"),
                                       "perte": r.get("perte"), "graine": r["graine"], "id": l["id"],
                                       "categorie": l["classe"], "taille_cat": l["taille_cat"],
                                       "groupe": l.get("groupe", i), "seuil_type": etiquette, "seuil": s,
                                       **mesures(prob > s, v)})
                pd.DataFrame(lignes).to_csv(partiel, index=False)
                seuils.append({"dataset": ds, "modele": r["modele"], "variante": r.get("variante"),
                               "graine": r["graine"], "seuil_calibre": s_cal,
                               "dice_lesions_val_calibre": choix["dice_lesions_val"], "taux_fa_val_calibre": choix["taux_fa_val"],
                               "dice_lesions_val_0.5": ref["dice_lesions_val"], "taux_fa_val_0.5": ref["taux_fa_val"]})
                pd.DataFrame(seuils).to_csv(os.path.join(a.sortie, f"{a.tag}_seuils_partiel.csv"), index=False)
                print(f"{nom} : seuil {s_cal:.2f} | {time.time() - t0:.0f} s", flush=True)

            cle = (r["modele"], r.get("variante"))
            if not a.sans_latence and cle not in deja_latence:
                deja_latence.add(cle)
                for taille in a.tailles_latence:
                    p50, p95, moy = latence(net, device, taille)
                    lat.append({"dataset": ds, "modele": r["modele"], "variante": r.get("variante"), "taille": taille,
                                "p50_ms": round(p50, 2), "p95_ms": round(p95, 2), "moyenne_ms": round(moy, 2),
                                "materiel": torch.cuda.get_device_name(0) if device.type == "cuda" else "cpu"})
            del net
            if device.type == "cuda":
                torch.cuda.empty_cache()

    parts = glob.glob(os.path.join(a.sortie, a.tag, "*.csv"))
    if parts:
        pd.concat([pd.read_csv(p) for p in parts]).to_csv(os.path.join(a.sortie, f"{a.tag}_par_image.csv"), index=False)
    if seuils:
        anciens = os.path.join(a.sortie, f"{a.tag}_seuils.csv")
        t = pd.DataFrame(seuils)
        if os.path.exists(anciens):
            t = pd.concat([pd.read_csv(anciens), t]).drop_duplicates(["dataset", "modele", "variante", "graine"], keep="last")
        t.to_csv(anciens, index=False)
    if lat:
        pd.DataFrame(lat).to_csv(os.path.join(a.sortie, f"{a.tag}_latence.csv"), index=False)
    print(f"\nTerminé. Résultats dans {a.sortie}/ ({a.tag}_par_image.csv, {a.tag}_seuils.csv, {a.tag}_latence.csv)")
