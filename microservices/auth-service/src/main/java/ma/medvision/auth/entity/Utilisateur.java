package ma.medvision.auth.entity;

import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Un compte de la plateforme (radiologue ou administrateur).
 * La logique propre au compte (blocage après plusieurs échecs) est ici,
 * dans l'entité, et non dispersée dans les services.
 */
@Entity
@Table(name = "utilisateur")
public class Utilisateur {

    @Id
    private UUID id;                                   // généré par le service, pas par la base

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "mot_de_passe_hash", nullable = false)
    private String motDePasseHash;

    @Column(name = "nom_affiche", nullable = false)
    private String nomAffiche;

    @Column(nullable = false)
    private boolean actif = true;

    @Column(name = "echecs_connexion", nullable = false)
    private int echecsConnexion;

    @Column(name = "bloque_jusqua")
    private Instant bloqueJusqua;

    @Column(name = "date_creation", nullable = false, updatable = false)
    private Instant dateCreation;

    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    // Relation N-N avec Role, à travers la table de jointure utilisateur_role.
    // EAGER : les rôles sont toujours nécessaires (ils vont dans le JWT).
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "utilisateur_role",
            joinColumns = @JoinColumn(name = "utilisateur_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected Utilisateur() {
    }

    public Utilisateur(String email, String motDePasseHash, String nomAffiche, Set<Role> roles) {
        this.id = UUID.randomUUID();
        this.email = email.trim().toLowerCase();
        this.motDePasseHash = motDePasseHash;
        this.nomAffiche = nomAffiche.trim();
        this.roles = new HashSet<>(roles);
        this.dateCreation = Instant.now();
    }

    /** Le compte est-il temporairement bloqué à cet instant ? */
    public boolean estBloque(Instant maintenant) {
        return bloqueJusqua != null && bloqueJusqua.isAfter(maintenant);
    }

    /** Mauvais mot de passe : on compte, et on bloque au-delà du maximum. */
    public void enregistrerEchec(int maxEchecs, Duration dureeBlocage, Instant maintenant) {
        echecsConnexion++;
        if (echecsConnexion >= maxEchecs) {
            bloqueJusqua = maintenant.plus(dureeBlocage);
            echecsConnexion = 0;
        }
    }

    /** Connexion réussie : on remet le compteur à zéro. */
    public void enregistrerSucces(Instant maintenant) {
        echecsConnexion = 0;
        bloqueJusqua = null;
        derniereConnexion = maintenant;
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getMotDePasseHash() { return motDePasseHash; }
    public String getNomAffiche() { return nomAffiche; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public int getEchecsConnexion() { return echecsConnexion; }
    public Instant getBloqueJusqua() { return bloqueJusqua; }
    public Instant getDateCreation() { return dateCreation; }
    public Instant getDerniereConnexion() { return derniereConnexion; }
    public Set<Role> getRoles() { return roles; }
    public void setRoles(Set<Role> roles) { this.roles = new HashSet<>(roles); }
}
