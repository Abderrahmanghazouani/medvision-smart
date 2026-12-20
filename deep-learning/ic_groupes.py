"""
MedVision Smart - Intervalles de confiance à 95 % par bootstrap PAR GROUPE (remarque de Hiba, point 4).

Les notebooks 04 et 05 tiraient les images une par une. Or les quasi-doublons d'un même groupe
ne sont pas indépendants : on tire ici les GROUPES avec remise (bootstrap par grappes), puis on
recalcule la moyenne sur toutes les images des groupes tirés. Aucun entraînement, aucun GPU.

    python ic_groupes.py
Sorties : outputs/v4/analyses/ic_groupes_modeles.csv (Dice moyen par modèle)
          outputs/v4/analyses/ic_groupes_ablations.csv (gains de l'ablation)
"""
import os
import numpy as np
import pandas as pd

N_BOOT = 10000
SORTIE = os.path.join("outputs", "v4", "analyses")
rng = np.random.default_rng(2026)


def groupes(dataset):
    f = "splits.csv" if dataset == "busi" else "splits_kvasir.csv"
    s = pd.read_csv(f)
    s = s[s.split == "test"]
    return dict(zip(s.id.astype(str), s.groupe))


def ic_groupe(serie, grp):
    """serie : valeur par image (index = id) ; bootstrap des groupes avec remise."""
    df = pd.DataFrame({"v": serie.values, "g": [grp[i] for i in serie.index]})
    par_g = df.groupby("g").v.agg(["sum", "count"])
    s, c = par_g["sum"].values, par_g["count"].values
    idx = rng.integers(0, len(s), size=(N_BOOT, len(s)))
    moy = s[idx].sum(1) / c[idx].sum(1)
    return np.percentile(moy, [2.5, 97.5]), len(s)


def ic_image(serie):
    v = serie.values
    idx = rng.integers(0, len(v), size=(N_BOOT, len(v)))
    return np.percentile(v[idx].mean(1), [2.5, 97.5])


os.makedirs(SORTIE, exist_ok=True)
res = pd.read_csv(os.path.join("outputs", "v2", "resultats_test_par_image.csv"))
lignes = []
for ds in ["busi", "kvasir"]:
    grp = groupes(ds)
    for m, d in res[res.dataset == ds].groupby("modele"):
        x = d.groupby(d.id.astype(str)).dice.mean()
        (gb, gh), ng = ic_groupe(x, grp)
        ib, ih = ic_image(x)
        lignes.append(dict(dataset=ds, modele=m, n_images=len(x), n_groupes=ng, dice=round(x.mean(), 4),
                           ic_image_bas=round(ib, 4), ic_image_haut=round(ih, 4),
                           ic_groupe_bas=round(gb, 4), ic_groupe_haut=round(gh, 4),
                           largeur_image=round(ih - ib, 4), largeur_groupe=round(gh - gb, 4)))
t = pd.DataFrame(lignes).sort_values(["dataset", "dice"], ascending=[True, False])
t.to_csv(os.path.join(SORTIE, "ic_groupes_modeles.csv"), index=False)
print(t.to_string(index=False))

# gains de l'ablation (notebook 05) : différence appariée par image, bootstrap par groupe
ab = os.path.join("outputs", "v3", "ablations_test_par_image.csv")
if os.path.exists(ab):
    a = pd.read_csv(ab)

    def par_image(df):
        return df.groupby(df.id.astype(str)).dice.mean()

    def diff_groupe(x, y, grp):
        d = (x - y).dropna()
        (b, h), _ = ic_groupe(d, grp)
        ib, ih = ic_image(d)
        return d.mean(), b, h, ib, ih

    lg = []
    for ds in ["busi", "kvasir"]:
        grp = groupes(ds)
        sp = a[(a.serie == "sans_pretrain") & (a.dataset == ds)]
        v2 = res[res.dataset == ds]
        A = par_image(v2[v2.modele == "cnn_simple"])
        B = par_image(sp[sp.modele == "resnet_sans_saut"])
        C = par_image(sp[sp.modele == "unet"])
        D = par_image(v2[v2.modele == "unet"])
        E = par_image(sp[sp.modele == "segformer"])
        F = par_image(v2[v2.modele == "segformer"])
        for nom, x, y in [("A->B taille et encodeur", B, A), ("B->C connexions de saut", C, B),
                          ("C->D pre-entrainement U-Net", D, C), ("E->F pre-entrainement SegFormer", F, E),
                          ("SegFormer - U-Net, de zero", E, C), ("SegFormer - U-Net, pre-entraines", F, D)]:
            m, b, h, ib, ih = diff_groupe(x, y, grp)
            lg.append(dict(dataset=ds, comparaison=nom, gain=round(m, 4), ic_image_bas=round(ib, 4), ic_image_haut=round(ih, 4),
                           ic_groupe_bas=round(b, 4), ic_groupe_haut=round(h, 4)))
    tg = pd.DataFrame(lg)
    tg.to_csv(os.path.join(SORTIE, "ic_groupes_ablations.csv"), index=False)
    print(tg.to_string(index=False))
