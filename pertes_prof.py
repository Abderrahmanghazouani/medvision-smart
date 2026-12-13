"""
MedVision Smart - Étude des pertes demandée par la prof (18 entraînements, environ 2 h).

    python pertes_prof.py                 # tout
    python pertes_prof.py --test          # test rapide : 1 entraînement, 64 images, 2 époques

Protocole :
    - meilleur modèle : SegFormer (lr 1e-4, comme en v2) ; mêmes réglages que train.py, SEULE la perte change ;
    - 3 pertes : bce_dice (contrôle, perte des expériences principales),
                 bce_tversky (beta = 0,7 : les lésions manquées pèsent plus),
                 bce_dice_contour (lambda = 0,5 : entropie croisée en plus sur la bande du contour) ;
    - 2 datasets x 3 graines (0, 1, 2).
Conseils de la prof appliqués :
    - chaque entraînement tourne dans un PROCESSUS SÉPARÉ (la mémoire GPU est entièrement rendue à la fin) ;
    - reprise automatique : un entraînement terminé (resume.json présent) est sauté ; en cas de coupure,
      relancer la même commande ne refait que l'entraînement interrompu ;
    - chaque entraînement écrit son journal complet dans journal.txt (dernière ligne = endroit du blocage).
Sorties : runs_pertes_prof/<perte>/<dataset>/segformer/graine<g>/ ; récapitulatif : outputs/v4/pertes_prof_validation.csv
"""
import argparse
import glob
import json
import os
import subprocess
import sys
import time

import pandas as pd

PERTES = ["bce_dice", "bce_tversky", "bce_dice_contour"]
DATASETS = ["busi", "kvasir"]
GRAINES = [0, 1, 2]
MODELE = "segformer"
RACINE = "runs_pertes_prof"


def lancer(ds, perte, g, lr, extra, sortie):
    dossier = os.path.join(sortie, perte, ds, MODELE, f"graine{g}")
    if os.path.exists(os.path.join(dossier, "resume.json")):
        print(f"  [déjà fait] {perte} | {ds} | graine {g}", flush=True)
        return "fait"
    os.makedirs(dossier, exist_ok=True)
    cmd = [sys.executable, "-u", "train.py", "--dataset", ds, "--modele", MODELE, "--graine", str(g),
           "--lr", str(lr), "--perte", perte, "--sortie", os.path.join(sortie, perte)] + extra
    t0 = time.time()
    with open(os.path.join(dossier, "journal.txt"), "w", encoding="utf-8") as journal:
        env = dict(os.environ, PYTHONIOENCODING="utf-8")    # accents corrects dans le journal sous Windows
        proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                                encoding="utf-8", errors="replace", env=env)
        for ligne in proc.stdout:
            journal.write(ligne)
            journal.flush()
            if "ép" in ligne or "Error" in ligne or "error" in ligne:
                print("    " + ligne.rstrip(), flush=True)
        code = proc.wait()
    statut = "ok" if code == 0 else f"ERREUR (code {code}) : voir {dossier}/journal.txt"
    print(f"  -> {statut} en {(time.time() - t0) / 60:.1f} min", flush=True)
    return statut


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--test", action="store_true", help="1 entraînement de 2 époques sur 64 images")
    a = ap.parse_args()
    lr = json.load(open("lr_choisis.json", encoding="utf-8")).get("busi", {}).get(MODELE, 1e-4)

    if a.test:
        lancer("busi", "bce_dice_contour", 0, lr, ["--limite", "64", "--epoques", "2"], "runs_pertes_prof_test")
        sys.exit(0)

    debut, erreurs = time.time(), []
    taches = [(ds, p, g) for ds in DATASETS for p in PERTES for g in GRAINES]
    for k, (ds, p, g) in enumerate(taches, 1):
        print(f"\n[{k}/{len(taches)}] {ds} | {MODELE} | {p} | graine {g} | écoulé {(time.time() - debut) / 60:.0f} min",
              flush=True)
        statut = lancer(ds, p, g, lr, [], RACINE)
        if statut.startswith("ERREUR"):
            erreurs.append((ds, p, g, statut))

    res = [json.load(open(f, encoding="utf-8"))
           for f in glob.glob(os.path.join(RACINE, "**", "resume.json"), recursive=True)]
    if res:
        t = pd.DataFrame(res)
        cols = [c for c in ["dice_val", "iou_val", "dice_lesions_val", "lesions_manquees_val",
                            "fausses_alertes_val", "meilleure_epoque", "temps_entrainement_s",
                            "memoire_gpu_max_mo"] if c in t.columns]
        rec = t.groupby(["dataset", "perte"])[cols].agg(["mean", "std"]).round(4)
        os.makedirs(os.path.join("outputs", "v4"), exist_ok=True)
        rec.to_csv(os.path.join("outputs", "v4", "pertes_prof_validation.csv"))
        print("\n=== Validation : moyenne et écart-type sur les graines ===\n" + rec.to_string())
    print(f"\nTerminé en {(time.time() - debut) / 60:.0f} min.")
    for e in erreurs:
        print("ÉCHEC :", e)
