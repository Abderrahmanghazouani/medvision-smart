"""
MedVision Smart - Analyses complémentaires sans GPU (remarques 1.2 et 2.1), à partir des résultats par image v2.

    python analyses_remarques.py

Entrées : outputs/v2/resultats_test_par_image.csv (7 algorithmes x 5 graines x images de test), splits*.csv
Sorties : outputs/v4/analyses/
    comparaisons_groupees_<ds>.csv   écart de Dice avec SegFormer, IC par bootstrap apparié PAR GROUPE,
                                     p-valeur de Wilcoxon exacte (non arrondie), et lecture « équivalence »
    erreurs_busi.csv                 lésions manquées, fausses alertes, sensibilité et spécificité de détection,
                                     Dice des lésions, par modèle
    erreurs_busi_categories.csv      Dice des lésions par type (bénigne / maligne) et par taille (tertiles)
    erreurs_kvasir_tailles.csv       Dice et IoU par taille de polype

Méthode statistique :
    - unité d'analyse : l'image, Dice moyenné sur les 5 graines (la variabilité d'entraînement est déjà moyennée) ;
    - bootstrap APPARIÉ PAR GROUPE : on tire avec remise les groupes de quasi-doublons (et non les images),
      puis on calcule l'écart moyen sur les images des groupes tirés ; les images corrélées restent ensemble ;
    - l'intervalle est aussi ajusté pour les 6 comparaisons avec SegFormer (Bonferroni, niveau 1 - 0,05/6),
      et la lecture repose sur cet intervalle ajusté, cohérent avec les p-valeurs corrigées par Holm ;
    - marge d'équivalence fixée à +/- 0,02 de Dice : deux modèles ne sont dits « équivalents » que si
      tout l'intervalle de confiance de leur écart est dans [-0,02 ; +0,02] ; sinon l'écart est seulement
      « non significatif » (absence de preuve, pas preuve d'absence).
"""
import os

import numpy as np
import pandas as pd
from scipy import stats

SORTIE = os.path.join("outputs", "v4", "analyses")
NOMS = {"otsu": "Otsu", "cnn_simple": "CNN simple", "unet": "U-Net", "unetpp": "U-Net++",
        "attention_unet": "Attention U-Net", "deeplabv3plus": "DeepLabV3+", "segformer": "SegFormer"}
B, MARGE, GRAINE = 5000, 0.02, 2026


def holm(p):
    p = np.asarray(p, float)
    ordre = np.argsort(p)
    m, ajust, cumul = len(p), np.empty(len(p)), 0.0
    for rang, i in enumerate(ordre):
        cumul = max(cumul, min(1.0, (m - rang) * p[i]))
        ajust[i] = cumul
    return ajust


def comparer(t, ds, groupes, ref="segformer", sous_ensemble=None):
    """Écart de Dice (ref - modèle) par image, IC bootstrap groupé, Wilcoxon, lecture."""
    piv = t.pivot_table(index="id", columns="modele", values="dice", aggfunc="mean")
    if sous_ensemble is not None:
        piv = piv.loc[piv.index.isin(sous_ensemble)]
    g = groupes.reindex(piv.index).fillna(-1).values
    # les images sans groupe connu forment chacune leur propre groupe
    g = np.where(g < 0, -np.arange(1, len(g) + 1), g)
    uniques = np.unique(g)
    idx_groupe = [np.where(g == u)[0] for u in uniques]
    rng = np.random.default_rng(GRAINE)
    lignes = []
    for mod in [m for m in piv.columns if m != ref]:
        d = (piv[ref] - piv[mod]).values
        moy = []
        for _ in range(B):
            tirage = rng.integers(len(uniques), size=len(uniques))
            sel = np.concatenate([idx_groupe[k] for k in tirage])
            moy.append(d[sel].mean())
        bas95, haut95 = np.percentile(moy, [2.5, 97.5])
        # IC ajusté pour les comparaisons multiples (Bonferroni) : cohérent avec les p-valeurs corrigées (Holm)
        a = 0.05 / (piv.shape[1] - 1)
        bas, haut = np.percentile(moy, [100 * a / 2, 100 * (1 - a / 2)])
        nz = d[d != 0]
        p = stats.wilcoxon(nz).pvalue if len(nz) > 0 else 1.0
        lignes.append({"dataset": ds, "comparaison": f"{NOMS[ref]} − {NOMS[mod]}", "n_images": len(d),
                       "n_groupes": len(uniques), "ecart_dice": d.mean(), "ic95_bas": bas95, "ic95_haut": haut95,
                       "ic_ajuste_bas": bas, "ic_ajuste_haut": haut, "niveau_ic_ajuste": 1 - a,
                       "p_wilcoxon": p})
    r = pd.DataFrame(lignes)
    r["p_holm"] = holm(r["p_wilcoxon"])

    def lecture(x):
        boot = x["ic_ajuste_bas"] > 0 or x["ic_ajuste_haut"] < 0      # l'écart MOYEN est établi
        wil = x["p_holm"] < 0.05                                       # le décalage des RANGS est établi
        gagnant = NOMS[ref] if x["ecart_dice"] > 0 else x["comparaison"].split(" − ")[1]
        if boot and wil:
            return f"{gagnant} meilleur (deux tests concordants)"
        if boot or wil:
            return f"indice en faveur de {gagnant}, non confirmé par les deux tests"
        if x["ic_ajuste_bas"] >= -MARGE and x["ic_ajuste_haut"] <= MARGE:
            return "équivalents (marge ±0,02)"
        return "non concluant : ni différence ni équivalence démontrée"
    r["lecture"] = r.apply(lecture, axis=1)
    r["p_holm_texte"] = r["p_holm"].map(lambda x: f"{x:.2e}" if x < 1e-3 else f"{x:.4f}")
    return r


def erreurs_busi(t):
    lignes = []
    for (mod, g), d in t.groupby(["modele", "graine"]):
        les, sain = d[d["categorie"] != "normal"], d[d["categorie"] == "normal"]
        manq = int((les["dice"] == 0).sum())          # Dice nul sur une lésion = aucun pixel trouvé
        fa = int((sain["dice"] == 0).sum())           # Dice nul sur une image saine = fausse alerte
        lignes.append({"modele": mod, "graine": g, "n_lesions": len(les), "lesions_manquees": manq,
                       "n_saines": len(sain), "fausses_alertes": fa,
                       "sensibilite_detection": 1 - manq / len(les), "specificite": 1 - fa / len(sain),
                       "dice_lesions": les["dice"].mean(), "dice_global": d["dice"].mean(),
                       "rappel_pixels_lesions": les["rappel"].mean()})
    e = pd.DataFrame(lignes)
    res = e.groupby("modele").agg(["mean", "std"]).drop(columns="graine", level=0)
    res.columns = [f"{a}_{b}" for a, b in res.columns]
    return res.round(3).rename(index=NOMS)


def main():
    os.makedirs(SORTIE, exist_ok=True)
    t = pd.read_csv(os.path.join("outputs", "v2", "resultats_test_par_image.csv"))
    sb = pd.read_csv("splits.csv").set_index("id")
    sk = pd.read_csv("splits_kvasir.csv").set_index("id")

    # ---- 1. comparaisons avec SegFormer, bootstrap apparié par groupe
    for ds, s in (("busi", sb), ("kvasir", sk)):
        td = t[t["dataset"] == ds]
        res = [comparer(td, ds, s["groupe"])]
        if ds == "busi":   # sans les images saines : la comparaison ne dépend plus des 18 images normales
            les = s.index[(s["split"] == "test") & (s["classe"] != "normal")]
            r2 = comparer(td, ds, s["groupe"], sous_ensemble=les)
            r2["dataset"] = "busi (lésions seules)"
            res.append(r2)
        out = pd.concat(res)
        out.round(4).to_csv(os.path.join(SORTIE, f"comparaisons_groupees_{ds}.csv"), index=False)
        print(f"\n=== {ds} : écart de Dice avec SegFormer (IC 95 % bootstrap groupé) ===")
        print(out[["dataset", "comparaison", "ecart_dice", "ic95_bas", "ic95_haut", "ic_ajuste_bas", "ic_ajuste_haut", "p_holm_texte", "lecture"]]
              .round(3).to_string(index=False))

    # ---- 2. erreurs de détection sur BUSI
    tb = t[t["dataset"] == "busi"]
    e = erreurs_busi(tb)
    e.to_csv(os.path.join(SORTIE, "erreurs_busi.csv"))
    print("\n=== BUSI : détection (moyenne sur 5 graines) ===")
    print(e[["lesions_manquees_mean", "n_lesions_mean", "fausses_alertes_mean", "n_saines_mean",
             "sensibilite_detection_mean", "specificite_mean", "dice_lesions_mean"]].to_string())

    # ---- 3. par type et par taille de lésion (BUSI) ; tertiles de surface calculés sur l'ENTRAÎNEMENT
    q1, q2 = sb[(sb["split"] == "train") & (sb["ratio_tumeur"] > 0)]["ratio_tumeur"].quantile([1 / 3, 2 / 3])
    def taille(r):
        return "petite" if r <= q1 else ("moyenne" if r <= q2 else "grande")
    tb = tb.assign(taille=tb["id"].map(sb["ratio_tumeur"]).map(taille))
    les = tb[tb["categorie"] != "normal"]
    cat = pd.concat([
        les.groupby(["modele", "categorie"])["dice"].mean().unstack(),
        les.groupby(["modele", "taille"])["dice"].mean().unstack()[["petite", "moyenne", "grande"]],
        les.assign(m=les["dice"] == 0).groupby(["modele", "taille"])["m"].sum().unstack()[["petite", "moyenne", "grande"]]
           .div(5).add_prefix("manquees_"),
    ], axis=1).round(3).rename(index=NOMS)
    cat.loc["n images"] = list(les[les["modele"] == "segformer"].groupby("categorie")["id"].nunique()) + \
        list(les[les["modele"] == "segformer"].groupby("taille")["id"].nunique()[["petite", "moyenne", "grande"]]) + [np.nan] * 3
    cat.to_csv(os.path.join(SORTIE, "erreurs_busi_categories.csv"))
    print(f"\n=== BUSI : Dice des lésions par type et par taille (tertiles d'entraînement : {q1:.4f}, {q2:.4f}) ===")
    print(cat.to_string())

    # ---- 4. Kvasir-SEG par taille de polype
    tk = t[t["dataset"] == "kvasir"].assign(taille=lambda x: x["id"].map(sk["taille_cat"]))
    kt = tk.groupby(["modele", "taille"])[["dice", "iou"]].mean().unstack().round(3).rename(index=NOMS)
    kt.to_csv(os.path.join(SORTIE, "erreurs_kvasir_tailles.csv"))
    print("\n=== Kvasir-SEG : Dice et IoU par taille de polype ===")
    print(kt.to_string())


if __name__ == "__main__":
    main()
