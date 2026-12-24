package ma.medvision.exam.entity;

/** Cycle de vie : CREE (P1) -> SEGMENTE (segmentation.terminee) -> VALIDE (masque.valide). */
public enum StatutExamen {
    CREE,
    SEGMENTE,
    VALIDE
}
