"""
MedVision Smart - Recherche d'hyperparamètres équitable, sur la VALIDATION uniquement.

    python recherche_hp.py --essais 8

Principe (remarque 1.3 : « accorder un budget comparable à chaque modèle ») :
    - un même tirage de N configurations est appliqué à TOUS les modèles et aux deux datasets :
      chaque architecture reçoit exactement les mêmes candidats, donc le même budget ;
    - la configuration 0 est le protocole v2 (référence) : la recherche ne peut pas faire pire sur la validation ;
    - une seule graine (0) par essai, puis le meilleur réglage est réentraîné avec 5 graines par run_all.py ;
    - critère de choix : Dice de validation ; à égalité (écart < 0,002), le moins de fausses alertes ;
    - le test n'est jamais chargé (train.py l'interdit).

Espace exploré (identique pour tous les modèles) :
    learning rate        3e-5, 1e-4, 3e-4, 1e-3
    weight decay         0, 1e-5, 1e-4, 1e-3          (AdamW si > 0)
    scheduler            aucun, cosine, plateau
    dropout              0, 0.1, 0.3                    (avant la couche de sortie)
    perte                bce_dice, dice
    lr de l'encodeur     x1, x0.1                       (fine-tuning de l'encodeur pré-entraîné)

Sorties :
    runs_hp/<dataset>/<modele>/cfg<k>/graine0/         un entraînement par configuration (reprise possible)
    hp_recherche.csv                                   toutes les configurations, scores de validation et coûts
    hp_choisis.json                                    configuration retenue par dataset et par modèle (lue par run_all.py --hp)
"""
import argparse
import glob
import json
import os
import time

import numpy as np
import pandas as pd

from models import MODELES
from train import SPLITS, charger_partition, entrainer

ESPACE = {
    "lr": [3e-5, 1e-4, 3e-4, 1e-3],
    "weight_decay": [0.0, 1e-5, 1e-4, 1e-3],
    "scheduler": ["aucun", "cosine", "plateau"],
    "dropout": [0.0, 0.1, 0.3],
    "perte": ["bce_dice", "dice"],
    "lr_encodeur": [1.0, 0.1],
}


def configurations(n, lr_v2, graine_tirage=2026):
    """Configuration 0 = protocole v2 (lr retenu en v2) ; puis n-1 tirages aléatoires fixés par graine_tirage,
    identiques pour tous les modèles (seul le lr de la configuration 0 dépend du modèle)."""
    rng = np.random.default_rng(graine_tirage)
    cfgs = [{"lr": lr_v2, "weight_decay": 0.0, "scheduler": "aucun", "dropout": 0.0,
             "perte": "bce_dice", "lr_encodeur": 1.0}]
    vus = set()
    while len(cfgs) < n:
        c = {k: v[rng.integers(len(v))] for k, v in ESPACE.items()}
        cle = tuple(c.values())
        if cle in vus:
            continue
        vus.add(cle)
        cfgs.append({k: (float(v) if isinstance(v, (float, np.floating)) else v) for k, v in c.items()})
    return cfgs


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--essais", type=int, default=8, help="nombre de configurations par modèle et par dataset")
    ap.add_argument("--datasets", nargs="+", default=list(SPLITS))
    ap.add_argument("--modeles", nargs="+", default=MODELES)
    ap.add_argument("--epoques", type=int, default=60)
    ap.add_argument("--patience", type=int, default=10)
    ap.add_argument("--sortie", default="runs_hp")
    ap.add_argument("--limite", type=int, default=None, help="test rapide sur N images")
    ap.add_argument("--sans-pretrain", action="store_true", help="test rapide hors ligne")
    a = ap.parse_args()

    lr_v2 = json.load(open("lr_choisis.json", encoding="utf-8")) if os.path.exists("lr_choisis.json") else {}
    from models import LR_DEFAUT
    total = len(a.datasets) * len(a.modeles) * a.essais
    n, debut = 0, time.time()
    for ds in a.datasets:
        print(f"\n=== Chargement de {ds} ===", flush=True)
        donnees = {s: charger_partition(ds, s, 256, a.limite) for s in ("train", "val")}
        for modele in a.modeles:
            cfgs = configurations(a.essais, lr_v2.get(ds, {}).get(modele, LR_DEFAUT[modele]))
            for k, cfg in enumerate(cfgs):
                n += 1
                var = f"cfg{k}"
                fichier = os.path.join(a.sortie, ds, modele, var, "graine0", "resume.json")
                if os.path.exists(fichier):
                    print(f"[{n}/{total}] déjà fait : {fichier}")
                    continue
                print(f"\n[{n}/{total}] {ds} | {modele} | {var} | {cfg} | écoulé {(time.time() - debut) / 60:.0f} min",
                      flush=True)
                entrainer(ds, modele, 0, lr=cfg["lr"], perte=cfg["perte"], epoques=a.epoques, patience=a.patience,
                          sortie=a.sortie, limite=a.limite, pretrained=not a.sans_pretrain, donnees=donnees,
                          weight_decay=cfg["weight_decay"], scheduler=cfg["scheduler"], dropout=cfg["dropout"],
                          lr_encodeur=cfg["lr_encodeur"], variante=var, verbeux=False)

    # ---- tableau de toutes les configurations et choix sur la validation
    lignes = [json.load(open(f, encoding="utf-8"))
              for f in glob.glob(os.path.join(a.sortie, "**", "resume.json"), recursive=True)]
    t = pd.DataFrame(lignes)
    cols = ["dataset", "modele", "variante", "lr", "weight_decay", "scheduler", "dropout", "perte", "lr_encodeur",
            "dice_val", "dice_lesions_val", "lesions_manquees_val", "fausses_alertes_val", "n_saines_val",
            "meilleure_epoque", "epoques_effectuees", "temps_entrainement_s"]
    t = t[[c for c in cols if c in t.columns]].sort_values(["dataset", "modele", "variante"])
    t.to_csv("hp_recherche.csv", index=False)

    choix = {}
    for (ds, mod), g in t.groupby(["dataset", "modele"]):
        g = g.sort_values("dice_val", ascending=False)
        top = g[g["dice_val"] >= g["dice_val"].iloc[0] - 0.002]          # quasi-égalité : moins de fausses alertes
        best = top.sort_values(["fausses_alertes_val", "dice_val"], ascending=[True, False]).iloc[0]
        choix.setdefault(ds, {})[mod] = {k: (best[k].item() if hasattr(best[k], "item") else best[k])
                                         for k in ["variante", "lr", "weight_decay", "scheduler", "dropout",
                                                   "perte", "lr_encodeur", "dice_val"]}
    json.dump(choix, open("hp_choisis.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
    cout = t.groupby(["dataset", "modele"])["temps_entrainement_s"].sum().div(60).round(1)
    print("\nCoût de la recherche (minutes GPU par modèle) :\n", cout.to_string())
    print("\nConfigurations retenues (hp_choisis.json) :\n", json.dumps(choix, indent=2, ensure_ascii=False))
