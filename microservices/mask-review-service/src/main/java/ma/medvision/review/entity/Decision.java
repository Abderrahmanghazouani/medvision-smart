package ma.medvision.review.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Une décision n'est jamais modifiée : on en crée une nouvelle (version suivante). */
@Entity
@Table(name = "decision")
public class Decision {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revue_id", nullable = false)
    private Revue revue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TypeDecision type;

    @Column(length = 1000)
    private String commentaire;

    @Column(name = "auteur_id", nullable = false)
    private UUID auteurId;

    /** Version MÉTIER de la décision (1, 2, 3...). Rien à voir avec revue.verrou, qui est technique. */
    @Column(nullable = false)
    private int version;

    @Column(nullable = false)
    private Instant date;

    @OneToOne(mappedBy = "decision", cascade = CascadeType.ALL, orphanRemoval = true)
    private MasqueCorrige masqueCorrige;

    protected Decision() {
        // pour JPA
    }

    Decision(Revue revue, TypeDecision type, String commentaire, UUID auteurId, int version) {
        this.id = UUID.randomUUID();
        this.revue = revue;
        this.type = type;
        this.commentaire = commentaire;
        this.auteurId = auteurId;
        this.version = version;
        this.date = Instant.now();
    }

    public void attacherMasque(String objectKey, int largeur, int hauteur) {
        this.masqueCorrige = new MasqueCorrige(this, objectKey, largeur, hauteur);
    }

    public UUID getId() { return id; }
    public Revue getRevue() { return revue; }
    public TypeDecision getType() { return type; }
    public String getCommentaire() { return commentaire; }
    public UUID getAuteurId() { return auteurId; }
    public int getVersion() { return version; }
    public Instant getDate() { return date; }
    public MasqueCorrige getMasqueCorrige() { return masqueCorrige; }
}
