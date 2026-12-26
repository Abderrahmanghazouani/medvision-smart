package ma.medvision.review.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** Le masque redessiné par le radiologue (fichier dans le bucket reviewed-masks). */
@Entity
@Table(name = "masque_corrige")
public class MasqueCorrige {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decision_id", nullable = false, unique = true)
    private Decision decision;

    @Column(name = "object_key", nullable = false)
    private String objectKey;

    @Column(nullable = false)
    private int largeur;

    @Column(nullable = false)
    private int hauteur;

    protected MasqueCorrige() {
        // pour JPA
    }

    MasqueCorrige(Decision decision, String objectKey, int largeur, int hauteur) {
        this.id = UUID.randomUUID();
        this.decision = decision;
        this.objectKey = objectKey;
        this.largeur = largeur;
        this.hauteur = hauteur;
    }

    public UUID getId() { return id; }
    public String getObjectKey() { return objectKey; }
    public int getLargeur() { return largeur; }
    public int getHauteur() { return hauteur; }
}
