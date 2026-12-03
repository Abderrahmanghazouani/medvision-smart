"""
MedVision Smart - Expériences complémentaires demandées pour la partie deep learning.

Trois séries, avec exactement le même protocole que run_all.py (Adam, BCE + Dice, lot de 8, 60 époques au
maximum, arrêt anticipé sur le Dice de validation, patience 10). Le TEST n'est jamais chargé ici.

1. reglage   taux d'apprentissage des réseaux SANS pré-entraînement, choisi sur la VALIDATION
             (graine 0, 1e-3 et 1e-4) -> écrit lr_ablation.json                         (12 entraînements)
2. pretrain  effet du pré-entraînement, de l'architecture et de la taille (remarque 2) :
             U-Net, SegFormer et ResNet34 sans saut, SANS pré-entraînement, 5 graines   (30 entraînements)
               CNN simple (1,75 M, sans saut, de zéro)          -> déjà fait (runs/)
               ResNet34 sans saut (~21 M, sans saut, de zéro)   -> effet de la taille de l'encodeur
               U-Net de zéro (24,4 M, avec sauts)               -> effet des connexions de saut
               U-Net pré-entraîné                               -> déjà fait (runs/) : effet du pré-entraînement
               SegFormer de zéro vs pré-entraîné                -> la supériorité de SegFormer vient-elle du pré-entraînement ?
3. volume    effet du volume de données (remarque 1) : U-Net et U-Net++ pré-entraînés, entraînés sur 25 % et
             50 % de l'entraînement (mêmes images pour les deux modèles ; 25 % inclus dans 50 %), graines 0 à 2
                                                                                        (24 entraînements)
Exemples :
    python ablations.py reglage
    python ablations.py pretrain
    python ablations.py volume
    python ablations.py tout                         # les trois, dans l'ordre (environ 5 à 6 h sur un RTX 3060)
    python ablations.py tout --limite 64 --epoques 2 --graines 0 --graines-volume 0 --sans-telechargement   # test rapide

Reprise automatique : un entraînement dont resume.json existe est sauté.
Sorties : runs_ablation/<série>/<dataset>/<modele>/graine<g>/ (historique.csv, resume.json, best.pth)
Analyse sur le test : 05_ablations.ipynb
"""
import argparse
import json
import os
import time

import numpy as np
import pandas as pd

from train import SPLITS, charger_partition, entrainer

RACINE = "runs_ablation"
FICHIER_LR = "lr_ablation.json"
MODELES_DE_ZERO = ["unet", "segformer", "resnet_sans_saut"]
MODELES_VOLUME = ["unet", "unetpp"]
FRACTIONS = [0.25, 0.5]
COLONNE_STRATE = {"busi": "classe", "kvasir": "taille_cat"}
GRAINE_SOUS_ENSEMBLE = 2026        # fixe : les mêmes images pour tous les modèles et toutes les graines


def sous_ensemble(dataset, fraction, limite=None):
    """Indices (dans l'ordre de charger_partition) d'un sous-ensemble de l'entraînement.

    Tirage PAR GROUPE de quasi-doublons et stratifié (classe pour BUSI, taille du polype pour Kvasir-SEG).
    Les groupes sont pris dans un ordre aléatoire fixe : le sous-ensemble à 25 % est inclus dans celui à 50 %.
    """
    df = pd.read_csv(SPLITS[dataset])
    df = df[df["split"] == "train"].reset_index(drop=True)
    if limite:
        df = df.head(limite)
    rng = np.random.RandomState(GRAINE_SOUS_ENSEMBLE)   # tirage fixe : mêmes images pour U-Net et U-Net++
    garde = []
    for _, d in df.groupby(COLONNE_STRATE[dataset]):      # stratification : chaque classe garde sa proportion
        groupes = d["groupe"].drop_duplicates().to_numpy().copy()
        rng.shuffle(groupes)                     # on tire des GROUPES de quasi-doublons, jamais des images isolées
        cible, n = fraction * len(d), 0
        for g in groupes:
            if n >= cible:
                break
            idx = d.index[d["groupe"] == g].tolist()
            garde += idx
            n += len(idx)
    return np.array(sorted(garde))


def deja_fait(sortie, dataset, modele, graine):
    return os.path.exists(os.path.join(sortie, dataset, modele, f"graine{graine}", "resume.json"))


def lancer(liste, a):
    """liste = [(serie, sortie, dataset, modele, graine, lr, pretrained, fraction)]"""
    total, debut, cache = len(liste), time.time(), {}
    for n, (serie, sortie, ds, mod, g, lr, pre, frac) in enumerate(liste, 1):
        if deja_fait(sortie, ds, mod, g):          # reprise automatique après une coupure
            print(f"[{n}/{total}] déjà fait : {serie} | {ds} | {mod} | graine {g}")
            continue
        if ds not in cache:
            print(f"\n=== Chargement de {ds} ===", flush=True)
            cache = {ds: {s: charger_partition(ds, s, 256, a.limite) for s in ("train", "val")}}
        donnees = cache[ds]
        if frac < 1:                               # série « volume » : on ne garde qu'une partie de l'entraînement
            idx = sous_ensemble(ds, frac, a.limite)
            Xtr, Ytr = donnees["train"]
            donnees = {"train": (Xtr[idx], Ytr[idx]), "val": donnees["val"]}
        print(f"\n[{n}/{total}] {serie} | {ds} | {mod} | graine {g} | lr {lr:g} | pré-entraîné {pre} | "
              f"{len(donnees['train'][0])} images d'entraînement | écoulé {(time.time() - debut) / 60:.0f} min", flush=True)
        entrainer(ds, mod, g, lr=lr, epoques=a.epoques, patience=a.patience, sortie=sortie,
                  limite=a.limite, pretrained=pre and not a.sans_telechargement, donnees=donnees)


def reglage(a):
    lrs = [1e-3, 1e-4]
    liste = [("reglage", os.path.join(RACINE, "reglage", f"lr{lr:g}"), ds, m, 0, lr, False, 1.0)
             for ds in a.datasets for m in MODELES_DE_ZERO for lr in lrs]
    lancer(liste, a)
    choix = {}
    for ds in a.datasets:
        for m in MODELES_DE_ZERO:
            scores = {}
            for lr in lrs:
                f = os.path.join(RACINE, "reglage", f"lr{lr:g}", ds, m, "graine0", "resume.json")
                if os.path.exists(f):
                    scores[lr] = json.load(open(f, encoding="utf-8"))["dice_val"]
            if scores:
                choix.setdefault(ds, {})[m] = max(scores, key=scores.get)   # meilleur Dice de validation
                print(f"{ds} | {m} : Dice val {scores} -> lr retenu {choix[ds][m]:g}")
    anciens = json.load(open(FICHIER_LR, encoding="utf-8")) if os.path.exists(FICHIER_LR) else {}
    for ds, d in choix.items():
        anciens.setdefault(ds, {}).update(d)
    json.dump(anciens, open(FICHIER_LR, "w", encoding="utf-8"), indent=2)
    print(f"Enregistré : {FICHIER_LR}")


def pretrain(a):
    lr_choisi = json.load(open(FICHIER_LR, encoding="utf-8")) if os.path.exists(FICHIER_LR) else {}
    if not lr_choisi:
        print(f"Attention : {FICHIER_LR} absent, lancez d'abord « python ablations.py reglage ». lr = 1e-3 par défaut.")
    sortie = os.path.join(RACINE, "sans_pretrain")
    liste = [("sans_pretrain", sortie, ds, m, g, lr_choisi.get(ds, {}).get(m, 1e-3), False, 1.0)
             for ds in a.datasets for m in MODELES_DE_ZERO for g in a.graines]
    lancer(liste, a)


def volume(a):
    liste = [(f"volume_f{int(f * 100)}", os.path.join(RACINE, f"volume_f{int(f * 100)}"), ds, m, g, 1e-4, True, f)
             for ds in a.datasets for f in FRACTIONS for m in MODELES_VOLUME for g in a.graines_volume]
    lancer(liste, a)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description="Expériences complémentaires (pré-entraînement, volume de données).")
    ap.add_argument("serie", choices=["reglage", "pretrain", "volume", "tout"])
    ap.add_argument("--datasets", nargs="+", default=list(SPLITS))
    ap.add_argument("--graines", nargs="+", type=int, default=[0, 1, 2, 3, 4])
    ap.add_argument("--graines-volume", nargs="+", type=int, default=[0, 1, 2])
    ap.add_argument("--epoques", type=int, default=60)
    ap.add_argument("--patience", type=int, default=10)
    ap.add_argument("--limite", type=int, default=None, help="n'utiliser que N images (test rapide)")
    ap.add_argument("--sans-telechargement", action="store_true",
                    help="test hors ligne : poids aléatoires même pour la série volume")
    a = ap.parse_args()
    if a.serie in ("reglage", "tout"):
        reglage(a)
    if a.serie in ("pretrain", "tout"):
        pretrain(a)
    if a.serie in ("volume", "tout"):
        volume(a)
    for ds in a.datasets:
        n = len(pd.read_csv(SPLITS[ds]).query("split == 'train'"))
        for f in FRACTIONS:
            print(f"{ds} : {f:.0%} de l'entraînement = {len(sous_ensemble(ds, f))} images sur {n}")
