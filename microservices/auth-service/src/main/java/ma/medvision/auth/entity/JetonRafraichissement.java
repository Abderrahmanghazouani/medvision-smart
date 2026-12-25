package ma.medvision.auth.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Jeton de rafraîchissement (7 jours). On ne stocke que son empreinte SHA-256 :
 * si la base fuit, les jetons ne sont pas réutilisables.
 */
@Entity
@Table(name = "jeton_rafraichissement")
public class JetonRafraichissement {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @Column(name = "valeur_hash", nullable = false, unique = true)
    private String valeurHash;

    @Column(nullable = false)
    private Instant expiration;

    @Column(nullable = false)
    private boolean revoque;

    @Column(name = "date_creation", nullable = false, updatable = false)
    private Instant dateCreation;

    protected JetonRafraichissement() {
    }

    public JetonRafraichissement(Utilisateur utilisateur, String valeurHash, Instant expiration) {
        this.id = UUID.randomUUID();
        this.utilisateur = utilisateur;
        this.valeurHash = valeurHash;
        this.expiration = expiration;
        this.dateCreation = Instant.now();
    }

    public boolean estExpire(Instant maintenant) {
        return !expiration.isAfter(maintenant);
    }

    public void revoquer() {
        this.revoque = true;
    }

    public UUID getId() { return id; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public String getValeurHash() { return valeurHash; }
    public Instant getExpiration() { return expiration; }
    public boolean isRevoque() { return revoque; }
}
