"""
MedVision Smart - Contribution : segmentation sensible aux lésions difficiles (pertes Tversky et contours).

    python contribution_pertes.py                       # U-Net et DeepLabV3+ (environ une nuit)
    python contribution_pertes.py --modeles unet deeplabv3plus segformer   # si le temps le permet

Protocole (remarques 3 et 4) :
    - même backbone, même partition, mêmes graines, même résolution, mêmes autres réglages (protocole v2) :
      SEULE la fonction de perte change, ce qui isole son effet ;
    - pertes comparées :
        bce_dice              contrôle (perte des expériences principales)
        bce_tversky           pénalise davantage les faux négatifs (lésions manquées), poids beta
        bce_tversky_contour   + entropie croisée sur la bande du contour, poids lambda
    - phase 1 (VALIDATION, graine 0) : beta choisi dans {0.6, 0.7, 0.8}, puis lambda dans {0.25, 0.5, 1.0} ;
      critère : meilleur Dice des lésions de validation parmi les réglages qui respectent le plafond
      de fausses alertes fixé AVANT le test (au plus 20 % des images saines de validation, BUSI) ;
    - phase 2 : les trois pertes retenues sont entraînées avec 5 graines (0 à 4).
    Le test est ensuite évalué par evaluation_v3.py --runs runs_pertes ; ces résultats sont exploratoires,
    le test ayant déjà été consulté.

Sorties :
    runs_pertes_selection/...      phase 1        pertes_selection.csv, pertes_choisies.json
    runs_pertes/<ds>/<modele>/<perte>/graine<g>/   phase 2        runs_pertes/recapitulatif_validation.csv
"""
import argparse
import glob
import json
import os
import time

import pandas as pd

from models import LR_DEFAUT
from train import SPLITS, charger_partition, entrainer

PLAFOND_FA = 0.20          # au plus 20 % de fausses alertes sur les images saines de validation (fixé avant le test)
BETAS = [0.6, 0.7, 0.8]
LAMBDAS = [0.25, 0.5, 1.0]


def taux_fa(r):
    return r["fausses_alertes_val"] / r["n_saines_val"] if r.get("n_saines_val") else 0.0


def choisir(resumes):
    """Meilleur Dice des lésions de validation parmi les réglages sous le plafond ; sinon le moins de fausses alertes."""
    ok = [r for r in resumes if taux_fa(r) <= PLAFOND_FA]
    if ok:
        return max(ok, key=lambda r: r["dice_lesions_val"])
    return min(resumes, key=taux_fa)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--datasets", nargs="+", default=list(SPLITS))
    ap.add_argument("--modeles", nargs="+", default=["unet", "deeplabv3plus"])
    ap.add_argument("--graines", nargs="+", type=int, default=[0, 1, 2, 3, 4])
    ap.add_argument("--epoques", type=int, default=60)
    ap.add_argument("--patience", type=int, default=10)
    ap.add_argument("--limite", type=int, default=None)
    ap.add_argument("--sans-pretrain", action="store_true")
    a = ap.parse_args()

    lr_v2 = json.load(open("lr_choisis.json", encoding="utf-8")) if os.path.exists("lr_choisis.json") else {}
    debut = time.time()
    choix_tous, lignes_sel = {}, []
    for ds in a.datasets:
        print(f"\n=== Chargement de {ds} ===", flush=True)
        donnees = {s: charger_partition(ds, s, 256, a.limite) for s in ("train", "val")}
        for modele in a.modeles:
            lr = lr_v2.get(ds, {}).get(modele, LR_DEFAUT[modele])
            commun = dict(lr=lr, epoques=a.epoques, patience=a.patience, limite=a.limite,
                          pretrained=not a.sans_pretrain, donnees=donnees, verbeux=False)

            def lancer(sortie, var, graine, perte, beta=0.7, lam=0.5):
                f = os.path.join(sortie, ds, modele, var, f"graine{graine}", "resume.json")
                if os.path.exists(f):
                    return json.load(open(f, encoding="utf-8"))
                print(f"{ds} | {modele} | {var} | graine {graine} | écoulé {(time.time() - debut) / 60:.0f} min", flush=True)
                return entrainer(ds, modele, graine, perte=perte, sortie=sortie, variante=var,
                                 beta_tversky=beta, lambda_contour=lam, **commun)

            # ---- phase 1 : choix de beta puis de lambda sur la validation (graine 0)
            res_b = [lancer("runs_pertes_selection", f"tversky_b{b}", 0, "bce_tversky", beta=b) for b in BETAS]
            beta = choisir(res_b)["beta_tversky"]
            res_l = [lancer("runs_pertes_selection", f"tversky_contour_b{beta}_l{l}", 0, "bce_tversky_contour",
                            beta=beta, lam=l) for l in LAMBDAS]
            lam = choisir(res_l)["lambda_contour"]
            choix_tous.setdefault(ds, {})[modele] = {"beta_tversky": beta, "lambda_contour": lam}
            lignes_sel += res_b + res_l

            # ---- phase 2 : trois pertes, 5 graines
            for g in a.graines:
                lancer("runs_pertes", "bce_dice", g, "bce_dice")
                lancer("runs_pertes", f"tversky_b{beta}", g, "bce_tversky", beta=beta)
                lancer("runs_pertes", f"tversky_contour_b{beta}_l{lam}", g, "bce_tversky_contour", beta=beta, lam=lam)

    json.dump(choix_tous, open("pertes_choisies.json", "w", encoding="utf-8"), indent=2)
    cols = ["dataset", "modele", "variante", "perte", "beta_tversky", "lambda_contour", "dice_val",
            "dice_lesions_val", "lesions_manquees_val", "n_lesions_val", "fausses_alertes_val", "n_saines_val"]
    pd.DataFrame(lignes_sel)[cols].to_csv("pertes_selection.csv", index=False)

    t = pd.DataFrame([json.load(open(f, encoding="utf-8"))
                      for f in glob.glob(os.path.join("runs_pertes", "**", "resume.json"), recursive=True)])
    g = t.groupby(["dataset", "modele", "variante"])[["dice_val", "dice_lesions_val", "lesions_manquees_val",
                                                       "fausses_alertes_val", "temps_entrainement_s"]].agg(["mean", "std"]).round(3)
    g.to_csv(os.path.join("runs_pertes", "recapitulatif_validation.csv"))
    print("\nRéglages retenus :", json.dumps(choix_tous, indent=2))
    print("\nValidation (moyenne et écart-type sur les graines) :\n", g.to_string())
