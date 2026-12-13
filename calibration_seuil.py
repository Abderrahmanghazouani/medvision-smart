"""
MedVision Smart - Calibration du seuil de décision (demande de la prof, aucun entraînement).

Pour chaque dataset, modèle et graine (les 60 best.pth de runs/) :
    1. prédictions (probabilités) sur la VALIDATION ;
    2. seuils de 0,10 à 0,90 par pas de 0,05 : on garde celui qui donne le meilleur Dice moyen en validation ;
    3. on applique ce seuil au TEST et on compare avec le seuil par défaut 0,5.
Le test ne sert jamais à choisir le seuil.

Exemple :  python calibration_seuil.py            (tout)
           python calibration_seuil.py --datasets busi --modeles unet --graines 0   (test rapide)
Sorties : outputs/v4/calibration_par_graine.csv, calibration_resume.csv, calibration_test_par_image.csv
"""
import argparse
import gc
import os
import time

import numpy as np
import pandas as pd
import torch

from models import MODELES, creer_modele
from train import SPLITS, lire_paire, vers_tenseur

SEUILS = np.round(np.arange(0.10, 0.90 + 1e-9, 0.05), 2)
SORTIE = os.path.join("outputs", "v4")


def charger(dataset, split, taille=256):
    """Lecture directe (charger_partition de train.py refuse le test, volontairement)."""
    df = pd.read_csv(SPLITS[dataset])
    df = df[df["split"] == split].reset_index(drop=True)
    paires = [lire_paire(l, taille) for _, l in df.iterrows()]
    return np.stack([p[0] for p in paires]), np.stack([p[1] for p in paires]).astype(bool), df


@torch.no_grad()
def probabilites(net, X, device, batch=8):
    out = []
    for k in range(0, len(X), batch):
        x, _ = vers_tenseur(X[k:k + batch], np.zeros(X[k:k + batch].shape[:3], np.uint8), device)
        out.append(torch.sigmoid(net(x))[:, 0].float().cpu().numpy())
    return np.concatenate(out)


def dice_iou_lot(pred, verite):
    """Dice et IoU par image, même règle que train.dice_iou (masque vide : 1 si rien n'est prédit, 0 sinon)."""
    vp = (pred & verite).sum(axis=(1, 2)).astype(np.float64)
    fp = (pred & ~verite).sum(axis=(1, 2))
    fn = (~pred & verite).sum(axis=(1, 2))
    vide = verite.sum(axis=(1, 2)) == 0
    rien = pred.sum(axis=(1, 2)) == 0
    with np.errstate(invalid="ignore", divide="ignore"):
        dice = np.where(vide, rien.astype(float), 2 * vp / (2 * vp + fp + fn))
        iou = np.where(vide, rien.astype(float), vp / (vp + fp + fn))
    return dice, iou


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--datasets", nargs="+", default=["busi", "kvasir"])
    ap.add_argument("--modeles", nargs="+", default=MODELES)
    ap.add_argument("--graines", nargs="+", type=int, default=[0, 1, 2, 3, 4])
    ap.add_argument("--runs", default="runs")
    a = ap.parse_args()
    os.makedirs(SORTIE, exist_ok=True)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print("Calcul sur :", device, flush=True)

    lignes, par_image = [], []
    debut = time.time()
    for ds in a.datasets:
        print(f"\n=== Chargement de {ds} (validation + test) ===", flush=True)
        Xva, Yva, _ = charger(ds, "val")
        Xte, Yte, df_te = charger(ds, "test")
        for mod in a.modeles:
            for g in a.graines:
                chemin = os.path.join(a.runs, ds, mod, f"graine{g}", "best.pth")
                if not os.path.exists(chemin):
                    print(f"  [absent] {chemin}", flush=True)
                    continue
                net = creer_modele(mod, pretrained=False)
                net.load_state_dict(torch.load(chemin, map_location="cpu"))
                net.to(device).eval()
                p_va, p_te = probabilites(net, Xva, device), probabilites(net, Xte, device)
                del net
                gc.collect()
                if device.type == "cuda":
                    torch.cuda.empty_cache()

                dice_val = [dice_iou_lot(p_va > s, Yva)[0].mean() for s in SEUILS]
                s_opt = float(SEUILS[int(np.argmax(dice_val))])        # choisi sur la validation uniquement
                d05, i05 = dice_iou_lot(p_te > 0.5, Yte)
                dop, iop = dice_iou_lot(p_te > s_opt, Yte)
                lignes.append({"dataset": ds, "modele": mod, "graine": g, "seuil_optimal": s_opt,
                               "dice_val_0.5": float(dice_val[list(SEUILS).index(0.5)]),
                               "dice_val_seuil_opt": float(max(dice_val)),
                               "dice_test_0.5": float(d05.mean()), "dice_test_seuil_opt": float(dop.mean()),
                               "iou_test_0.5": float(i05.mean()), "iou_test_seuil_opt": float(iop.mean()),
                               "gain_dice_test": float(dop.mean() - d05.mean())})
                for k in range(len(Yte)):
                    par_image.append({"dataset": ds, "modele": mod, "graine": g, "id": df_te.loc[k, "id"],
                                      "dice_0.5": float(d05[k]), "dice_seuil_opt": float(dop[k])})
                l = lignes[-1]
                print(f"  {ds:6s} {mod:15s} g{g} | seuil {s_opt:.2f} | Dice test 0.5 = {l['dice_test_0.5']:.3f}"
                      f" -> seuil opt = {l['dice_test_seuil_opt']:.3f} ({l['gain_dice_test']:+.3f})"
                      f" | {time.time() - debut:.0f} s", flush=True)
                pd.DataFrame(lignes).to_csv(os.path.join(SORTIE, "calibration_par_graine.csv"), index=False)

    df = pd.DataFrame(lignes)
    pd.DataFrame(par_image).to_csv(os.path.join(SORTIE, "calibration_test_par_image.csv"), index=False)
    if df.empty:
        print("Aucun modèle trouvé.")
        return
    resume = df.groupby(["dataset", "modele"]).agg(
        seuil_moyen=("seuil_optimal", "mean"), seuil_std=("seuil_optimal", "std"),
        dice_test_05_moy=("dice_test_0.5", "mean"), dice_test_05_std=("dice_test_0.5", "std"),
        dice_test_opt_moy=("dice_test_seuil_opt", "mean"), dice_test_opt_std=("dice_test_seuil_opt", "std"),
        gain_moy=("gain_dice_test", "mean"), gain_std=("gain_dice_test", "std"), n_graines=("graine", "count"),
    ).round(4).reset_index()
    try:   # Wilcoxon apparié par image (moyenne sur les graines) : seuil optimal vs 0,5
        from scipy.stats import wilcoxon
        pi = pd.DataFrame(par_image).groupby(["dataset", "modele", "id"])[["dice_0.5", "dice_seuil_opt"]].mean()
        pv = {}
        for (ds, mod), grp in pi.groupby(level=[0, 1]):
            diff = grp["dice_seuil_opt"] - grp["dice_0.5"]
            pv[(ds, mod)] = float(wilcoxon(diff).pvalue) if (diff != 0).any() else 1.0
        resume["p_wilcoxon"] = [round(pv[(d, m)], 4) for d, m in zip(resume["dataset"], resume["modele"])]
    except ImportError:
        print("scipy absent : pas de test de Wilcoxon")
    resume.to_csv(os.path.join(SORTIE, "calibration_resume.csv"), index=False)
    print("\n=== Résumé (moyenne sur les graines) ===")
    print(resume.to_string(index=False))
    print(f"\nTerminé en {time.time() - debut:.0f} s. Résultats dans {SORTIE}/")


if __name__ == "__main__":
    main()
