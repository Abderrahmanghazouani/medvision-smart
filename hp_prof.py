"""
MedVision Smart - Recherche d'hyperparamètres selon le protocole de la prof (environ 4 à 5 h).

    python hp_prof.py              # phase 1 puis phase 2
    python hp_prof.py --test       # test rapide : 1 entraînement, 64 images, 2 époques

Protocole :
    - les 2 meilleurs modèles EN VALIDATION (v2, moyenne des 2 datasets) : SegFormer et DeepLabV3+ ;
    - phase 1 : 8 configurations par modèle et par dataset, 1 graine (0), choix sur la VALIDATION.
      Les configurations sont celles de recherche_hp.py (même tirage pour tous les modèles) :
      cfg0 = protocole v2 (référence), puis 7 tirages (lr, weight decay, scheduler, dropout, perte, lr de l'encodeur) ;
    - critère : meilleur Dice de validation ; à quasi-égalité (< 0,002), le moins de fausses alertes ;
    - phase 2 : la configuration retenue est réentraînée avec les graines 1 à 4 (la graine 0 vient de la phase 1),
      puis comparée au protocole v2 (runs/, 5 graines) ;
    - chaque entraînement tourne dans un PROCESSUS SÉPARÉ, avec reprise automatique et un journal.txt.
Sorties : runs_hp_prof/... ; outputs/v4/hp_prof_phase1.csv, hp_prof_choix.json, hp_prof_resultat.csv
"""
import argparse
import glob
import json
import os
import subprocess
import sys
import time

import pandas as pd

from models import LR_DEFAUT
from recherche_hp import configurations

MODELES = ["segformer", "deeplabv3plus"]
DATASETS = ["busi", "kvasir"]
N_ESSAIS = 8
RACINE = "runs_hp_prof"
SORTIE = os.path.join("outputs", "v4")


def arguments(cfg):
    return ["--lr", str(cfg["lr"]), "--perte", cfg["perte"], "--weight-decay", str(cfg["weight_decay"]),
            "--scheduler", cfg["scheduler"], "--dropout", str(cfg["dropout"]), "--lr-encodeur", str(cfg["lr_encodeur"])]


def lancer(ds, mod, g, cfg, sortie, extra=()):
    dossier = os.path.join(sortie, ds, mod, f"graine{g}")
    fichier = os.path.join(dossier, "resume.json")
    if os.path.exists(fichier):
        print("  [déjà fait]", flush=True)
        return json.load(open(fichier, encoding="utf-8"))
    os.makedirs(dossier, exist_ok=True)
    cmd = [sys.executable, "-u", "train.py", "--dataset", ds, "--modele", mod, "--graine", str(g),
           "--sortie", sortie] + arguments(cfg) + list(extra)
    t0 = time.time()
    with open(os.path.join(dossier, "journal.txt"), "w", encoding="utf-8") as journal:
        env = dict(os.environ, PYTHONIOENCODING="utf-8")
        proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                                encoding="utf-8", errors="replace", env=env)
        for ligne in proc.stdout:
            journal.write(ligne)
            journal.flush()
            if " ép " in ligne or "rror" in ligne:
                print("    " + ligne.rstrip(), flush=True)
        code = proc.wait()
    if code != 0 or not os.path.exists(fichier):
        print(f"  -> ERREUR (code {code}) : voir {dossier}/journal.txt", flush=True)
        return None
    r = json.load(open(fichier, encoding="utf-8"))
    print(f"  -> Dice val {r['dice_val']:.4f} en {(time.time() - t0) / 60:.1f} min", flush=True)
    return r


def choisir(lignes):
    t = pd.DataFrame(lignes).sort_values("dice_val", ascending=False)
    top = t[t["dice_val"] >= t["dice_val"].iloc[0] - 0.002]
    return top.sort_values(["fausses_alertes_val", "dice_val"], ascending=[True, False]).iloc[0]


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--test", action="store_true")
    a = ap.parse_args()
    lr_v2 = json.load(open("lr_choisis.json", encoding="utf-8"))
    os.makedirs(SORTIE, exist_ok=True)

    if a.test:
        cfg = configurations(N_ESSAIS, 1e-4)[3]
        print("Test :", cfg)
        lancer("busi", "deeplabv3plus", 0, cfg, "runs_hp_prof_test", ["--limite", "64", "--epoques", "2"])
        sys.exit(0)

    debut = time.time()
    # ---------------- phase 1 : 8 configurations, graine 0
    phase1, choix = [], {}
    n, total = 0, len(DATASETS) * len(MODELES) * N_ESSAIS
    for ds in DATASETS:
        for mod in MODELES:
            cfgs = configurations(N_ESSAIS, lr_v2.get(ds, {}).get(mod, LR_DEFAUT[mod]))
            essais = []
            for k, cfg in enumerate(cfgs):
                n += 1
                print(f"\n[phase 1 : {n}/{total}] {ds} | {mod} | cfg{k} | {cfg} | écoulé {(time.time() - debut) / 60:.0f} min",
                      flush=True)
                r = lancer(ds, mod, 0, cfg, os.path.join(RACINE, "phase1", f"cfg{k}"))
                if r:
                    essais.append({"dataset": ds, "modele": mod, "cfg": f"cfg{k}", **cfg,
                                   "dice_val": r["dice_val"], "fausses_alertes_val": r.get("fausses_alertes_val", 0),
                                   "lesions_manquees_val": r.get("lesions_manquees_val"),
                                   "meilleure_epoque": r["meilleure_epoque"],
                                   "temps_entrainement_s": r["temps_entrainement_s"]})
            phase1 += essais
            pd.DataFrame(phase1).to_csv(os.path.join(SORTIE, "hp_prof_phase1.csv"), index=False)
            if essais:
                b = choisir(essais)
                choix.setdefault(ds, {})[mod] = {k: (b[k].item() if hasattr(b[k], "item") else b[k])
                                                 for k in ["cfg", "lr", "weight_decay", "scheduler", "dropout",
                                                           "perte", "lr_encodeur", "dice_val"]}
    json.dump(choix, open(os.path.join(SORTIE, "hp_prof_choix.json"), "w", encoding="utf-8"), indent=2)
    print("\nConfigurations retenues sur la validation :\n" + json.dumps(choix, indent=2, ensure_ascii=False))

    # ---------------- phase 2 : configuration retenue, graines 1 à 4
    lignes = []
    for ds in DATASETS:
        for mod in MODELES:
            c = choix.get(ds, {}).get(mod)
            if not c:
                continue
            cfg = {k: c[k] for k in ["lr", "weight_decay", "scheduler", "dropout", "perte", "lr_encodeur"]}
            dices = [c["dice_val"]]                               # graine 0 = phase 1
            for g in [1, 2, 3, 4]:
                print(f"\n[phase 2] {ds} | {mod} | {c['cfg']} | graine {g} | écoulé {(time.time() - debut) / 60:.0f} min",
                      flush=True)
                r = lancer(ds, mod, g, cfg, os.path.join(RACINE, "phase2", c["cfg"]))
                if r:
                    dices.append(r["dice_val"])
            v2 = [json.load(open(f, encoding="utf-8"))["dice_val"]
                  for f in glob.glob(os.path.join("runs", ds, mod, "graine*", "resume.json"))]
            s, s2 = pd.Series(dices), pd.Series(v2)
            lignes.append({"dataset": ds, "modele": mod, "config_retenue": c["cfg"],
                           "dice_val_config_retenue": f"{s.mean():.4f} ± {s.std():.4f} ({len(s)} graines)",
                           "dice_val_protocole_v2": f"{s2.mean():.4f} ± {s2.std():.4f} ({len(s2)} graines)",
                           "gain": round(s.mean() - s2.mean(), 4)})
    res = pd.DataFrame(lignes)
    res.to_csv(os.path.join(SORTIE, "hp_prof_resultat.csv"), index=False)
    print("\n=== Configuration retenue vs protocole v2 (validation, 5 graines) ===\n" + res.to_string(index=False))
    print(f"\nTerminé en {(time.time() - debut) / 60:.0f} min.")
