"""
MedVision Smart - Les 6 réseaux de segmentation comparés (Otsu est à part : otsu.py).

Tous les modèles reçoivent une image (N, 3, 256, 256) normalisée ImageNet
et renvoient des logits (N, 1, 256, 256) : sigmoid(logits) > 0,5 = pixel de lésion.

    cnn_simple      CNN encodeur-décodeur SANS skip connections (même architecture que le notebook 02)
    unet            U-Net, encodeur ResNet34 pré-entraîné ImageNet
    unetpp          U-Net++, même encodeur
    attention_unet  Attention U-Net (Oktay et al., 2018) : portes d'attention sur les skip connections, même encodeur
    deeplabv3plus   DeepLabV3+, même encodeur (convolutions dilatées ASPP)
    segformer       SegFormer, encodeur Mix Transformer MiT-B2 pré-entraîné ImageNet

Ablation (remarques de la partie deep learning, ablations.py) :
    resnet_sans_saut  même encodeur ResNet34 et même décodeur que U-Net, mais SANS connexion de saut
"""
import torch
import torch.nn as nn
import torch.nn.functional as F
import segmentation_models_pytorch as smp

MODELES = ["cnn_simple", "unet", "unetpp", "attention_unet", "deeplabv3plus", "segformer"]
MODELES_ABLATION = ["resnet_sans_saut"]   # hors de run_all.py : utilisé seulement par ablations.py

NOMS = {
    "cnn_simple": "CNN simple", "unet": "U-Net", "unetpp": "U-Net++",
    "attention_unet": "Attention U-Net", "deeplabv3plus": "DeepLabV3+", "segformer": "SegFormer",
    "resnet_sans_saut": "ResNet34 sans saut",
}

# Learning rate par défaut de chaque modèle (choisi sur la validation : notebooks 02, 03 et run_all --lrs)
LR_DEFAUT = {
    "cnn_simple": 1e-3,       # entraîné de zéro : préfère des pas plus grands
    "unet": 1e-4,             # encodeur pré-entraîné : petits pas
    "unetpp": 1e-4,
    "attention_unet": 1e-4,
    "deeplabv3plus": 1e-4,
    "segformer": 1e-4,
    "resnet_sans_saut": 1e-4,
}


# ---------------------------------------------------------------- CNN simple
def bloc_conv(entree, sortie):
    """Deux convolutions 3x3 + BatchNorm + ReLU."""
    return nn.Sequential(
        # padding=1 : une convolution 3x3 garde la taille de l'image. BatchNorm stabilise l'apprentissage,
        # ReLU apporte la non-linéarité. Deux convolutions à la suite voient une zone de 5x5 pixels.
        nn.Conv2d(entree, sortie, 3, padding=1), nn.BatchNorm2d(sortie), nn.ReLU(inplace=True),
        nn.Conv2d(sortie, sortie, 3, padding=1), nn.BatchNorm2d(sortie), nn.ReLU(inplace=True),
    )


class CNNSimple(nn.Module):
    """Encodeur-décodeur SANS skip connections : 4 niveaux de réduction, un goulot, 4 niveaux d'agrandissement."""

    def __init__(self, in_channels=3, f=16):
        super().__init__()
        # Encodeur : le nombre de filtres double à chaque niveau (16, 32, 64, 128) pendant que l'image est
        # divisée par 2 : on échange de la résolution contre des caractéristiques plus abstraites.
        self.enc1, self.enc2 = bloc_conv(in_channels, f), bloc_conv(f, 2 * f)
        self.enc3, self.enc4 = bloc_conv(2 * f, 4 * f), bloc_conv(4 * f, 8 * f)
        self.pool = nn.MaxPool2d(2)                    # divise la hauteur et la largeur par 2
        self.centre = bloc_conv(8 * f, 16 * f)         # goulot : 16 x 16 pixels, 256 filtres
        # Décodeur : convolution transposée (agrandissement x2 appris), puis deux convolutions.
        self.up4, self.dec4 = nn.ConvTranspose2d(16 * f, 8 * f, 2, stride=2), bloc_conv(8 * f, 8 * f)
        self.up3, self.dec3 = nn.ConvTranspose2d(8 * f, 4 * f, 2, stride=2), bloc_conv(4 * f, 4 * f)
        self.up2, self.dec2 = nn.ConvTranspose2d(4 * f, 2 * f, 2, stride=2), bloc_conv(2 * f, 2 * f)
        self.up1, self.dec1 = nn.ConvTranspose2d(2 * f, f, 2, stride=2), bloc_conv(f, f)
        self.sortie = nn.Conv2d(f, 1, 1)               # 1 canal = logit « lésion » pour chaque pixel

    def forward(self, x):
        # 256 -> 128 -> 64 -> 32 -> 16 pixels. Aucune sortie de l'encodeur n'est gardée pour le décodeur :
        # c'est la différence avec U-Net, et la raison des contours flous de ce modèle.
        x = self.pool(self.enc1(x))
        x = self.pool(self.enc2(x))
        x = self.pool(self.enc3(x))
        x = self.pool(self.enc4(x))
        x = self.centre(x)
        x = self.dec4(self.up4(x))                     # 16 -> 32 -> 64 -> 128 -> 256 pixels
        x = self.dec3(self.up3(x))
        x = self.dec2(self.up2(x))
        x = self.dec1(self.up1(x))
        return self.sortie(x)


# ---------------------------------------------------------------- Attention U-Net
class PorteAttention(nn.Module):
    """Porte d'attention (Oktay et al., 2018) : le décodeur (g) indique quelles zones du skip (x) garder."""

    def __init__(self, ch_g, ch_x, ch_inter):
        super().__init__()
        self.wg = nn.Sequential(nn.Conv2d(ch_g, ch_inter, 1), nn.BatchNorm2d(ch_inter))
        self.wx = nn.Sequential(nn.Conv2d(ch_x, ch_inter, 1), nn.BatchNorm2d(ch_inter))
        self.psi = nn.Sequential(nn.Conv2d(ch_inter, 1, 1), nn.BatchNorm2d(1), nn.Sigmoid())

    def forward(self, g, x):
        # wg et wx projettent g et x dans un même espace (convolutions 1x1) ; leur somme est forte là où le
        # décodeur ET l'encodeur « voient » quelque chose. psi la réduit à 1 canal, la sigmoïde la met dans [0, 1].
        alpha = self.psi(F.relu(self.wg(g) + self.wx(x)))   # carte d'attention entre 0 et 1
        return x * alpha                               # alpha proche de 0 : détail effacé ; proche de 1 : conservé


class BlocDecodeurAttention(nn.Module):
    def __init__(self, ch_in, ch_skip, ch_out):
        super().__init__()
        self.porte = PorteAttention(ch_in, ch_skip, max(ch_skip // 2, 8)) if ch_skip else None
        self.conv = bloc_conv(ch_in + ch_skip, ch_out)

    def forward(self, x, skip=None):
        x = F.interpolate(x, scale_factor=2, mode="nearest")   # agrandit x2 la carte du décodeur
        if skip is not None:
            # La connexion de saut passe d'abord par la porte, puis est concaténée (axe des canaux) au décodeur.
            x = torch.cat([x, self.porte(x, skip)], dim=1)
        return self.conv(x)


class AttentionUNet(nn.Module):
    """U-Net à portes d'attention, avec le même encodeur ResNet34 et les mêmes canaux de décodeur que smp.Unet."""

    def __init__(self, encoder_weights="imagenet", in_channels=3, decoder_channels=(256, 128, 64, 32, 16)):
        super().__init__()
        self.encoder = smp.encoders.get_encoder("resnet34", in_channels=in_channels, depth=5, weights=encoder_weights)
        ch = list(self.encoder.out_channels)          # (3, 64, 64, 128, 256, 512)
        skips = ch[1:-1][::-1] + [0]                  # (256, 128, 64, 64, 0)
        entrees = [ch[-1]] + list(decoder_channels[:-1])
        self.blocs = nn.ModuleList(
            [BlocDecodeurAttention(i, s, o) for i, s, o in zip(entrees, skips, decoder_channels)])
        self.tete = nn.Conv2d(decoder_channels[-1], 1, 3, padding=1)

    def forward(self, x):
        f = self.encoder(x)                            # 6 cartes : l'entrée puis 5 niveaux (128, 64, 32, 16, 8 pixels)
        # Sauts du plus profond au plus fin (16, 32, 64, 128 pixels) ; le dernier bloc (256 pixels) n'en a pas.
        skips = f[1:-1][::-1] + [None]
        y = f[-1]                                      # point de départ du décodeur : le goulot (8 x 8)
        for bloc, s in zip(self.blocs, skips):
            y = bloc(y, s)
        return self.tete(y)


class ResNetSansSaut(nn.Module):
    """Ablation : même encodeur ResNet34 et mêmes blocs de décodeur que U-Net, mais AUCUNE connexion de saut.

    Comparé à U-Net (même encodeur, même décodeur, même pré-entraînement ou non), il isole l'effet des connexions
    de saut ; comparé au CNN simple (aucun saut, aucun pré-entraînement), il isole l'effet de la taille du réseau.
    """

    def __init__(self, encoder_weights="imagenet", in_channels=3, decoder_channels=(256, 128, 64, 32, 16)):
        super().__init__()
        self.encoder = smp.encoders.get_encoder("resnet34", in_channels=in_channels, depth=5, weights=encoder_weights)
        ch = list(self.encoder.out_channels)
        entrees = [ch[-1]] + list(decoder_channels[:-1])
        self.blocs = nn.ModuleList(
            [BlocDecodeurAttention(i, 0, o) for i, o in zip(entrees, decoder_channels)])   # 0 = pas de saut
        self.tete = nn.Conv2d(decoder_channels[-1], 1, 3, padding=1)

    def forward(self, x):
        y = self.encoder(x)[-1]          # seule la sortie la plus profonde (8 x 8) est utilisée
        for bloc in self.blocs:
            y = bloc(y)
        return self.tete(y)


# ---------------------------------------------------------------- fabrique
def creer_modele(nom, pretrained=True):
    """Construit le réseau `nom`. pretrained=False : poids aléatoires (tests rapides, sans téléchargement)."""
    w = "imagenet" if pretrained else None             # None : encodeur initialisé au hasard (entraîné de zéro)
    # classes=1 : une seule sortie par pixel (lésion / fond), car la segmentation est binaire.
    if nom == "cnn_simple":
        return CNNSimple(in_channels=3)
    if nom == "unet":
        return smp.Unet("resnet34", encoder_weights=w, in_channels=3, classes=1)
    if nom == "unetpp":
        return smp.UnetPlusPlus("resnet34", encoder_weights=w, in_channels=3, classes=1)
    if nom == "attention_unet":
        return AttentionUNet(encoder_weights=w, in_channels=3)
    if nom == "deeplabv3plus":
        return smp.DeepLabV3Plus("resnet34", encoder_weights=w, in_channels=3, classes=1)
    if nom == "segformer":
        return smp.Segformer("mit_b2", encoder_weights=w, in_channels=3, classes=1)
    if nom == "resnet_sans_saut":
        return ResNetSansSaut(encoder_weights=w, in_channels=3)
    raise ValueError(f"Modèle inconnu : {nom}. Choix : {MODELES + MODELES_ABLATION}")


def complexite(modele):
    # Compte les paramètres entraînables et les couches qui portent des poids (convolutions et couches linéaires) ;
    # BatchNorm et ReLU ne sont pas comptées comme couches.
    """Nombre de paramètres et de couches à poids (convolutions, convolutions transposées, linéaires)."""
    n_params = sum(p.numel() for p in modele.parameters())
    n_couches = sum(isinstance(m, (nn.Conv2d, nn.ConvTranspose2d, nn.Linear)) for m in modele.modules())
    return {"n_parametres": int(n_params), "n_couches": int(n_couches)}


if __name__ == "__main__":
    # python models.py  -> tableau de complexité des 6 réseaux (pour le rapport)
    import pandas as pd
    lignes = []
    for nom in MODELES + MODELES_ABLATION:
        m = creer_modele(nom, pretrained=False).eval()
        with torch.no_grad():
            sortie = m(torch.zeros(1, 3, 256, 256))
        assert sortie.shape == (1, 1, 256, 256), (nom, sortie.shape)
        lignes.append({"modele": NOMS[nom], **complexite(m)})
    t = pd.DataFrame(lignes)
    t["parametres_M"] = (t["n_parametres"] / 1e6).round(2)
    print(t[["modele", "n_couches", "parametres_M"]].to_string(index=False))
