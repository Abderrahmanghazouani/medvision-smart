package ma.medvision.exam.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Un examen = une image + des métadonnées fictives.
 * L'UUID est généré par le service lui-même (il circule ensuite vers les autres services).
 */
@Entity
@Table(name = "examen")
public class Examen {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @Enumerated(EnumType.STRING)              // stocké en texte : "BUSI", pas 0
    @Column(name = "jeu_donnees", nullable = false, length = 10)
    private JeuDonnees jeuDonnees;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Modalite modalite;

    @Column(name = "date_examen")
    private LocalDate dateExamen;

    @Column(length = 500)
    private String commentaire;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatutExamen statut;

    @Column(name = "cree_par", nullable = false)
    private UUID creePar;

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;

    // Composition : l'image n'existe pas sans son examen (supprimée avec lui)
    @OneToOne(mappedBy = "examen", cascade = CascadeType.ALL, orphanRemoval = true)
    private Image image;

    @OneToMany(mappedBy = "examen", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Metadonnee> metadonnees = new ArrayList<>();

    protected Examen() {
        // pour JPA
    }

    public Examen(String reference, JeuDonnees jeuDonnees, Modalite modalite, UUID creePar) {
        this.id = UUID.randomUUID();
        this.reference = reference;
        this.jeuDonnees = jeuDonnees;
        this.modalite = modalite;
        this.creePar = creePar;
        this.statut = StatutExamen.CREE;
        this.dateCreation = Instant.now();
    }

    /** Relie l'image à l'examen (les deux côtés de la relation). */
    public void attacherImage(Image image) {
        image.setExamen(this);
        this.image = image;
    }

    public void ajouterMetadonnee(String cle, String valeur) {
        metadonnees.add(new Metadonnee(this, cle, valeur));
    }

    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public JeuDonnees getJeuDonnees() { return jeuDonnees; }
    public Modalite getModalite() { return modalite; }
    public LocalDate getDateExamen() { return dateExamen; }
    public void setDateExamen(LocalDate dateExamen) { this.dateExamen = dateExamen; }
    public String getCommentaire() { return commentaire; }
    public void setCommentaire(String commentaire) { this.commentaire = commentaire; }
    public StatutExamen getStatut() { return statut; }
    public void setStatut(StatutExamen statut) { this.statut = statut; }
    public UUID getCreePar() { return creePar; }
    public Instant getDateCreation() { return dateCreation; }
    public Image getImage() { return image; }
    public List<Metadonnee> getMetadonnees() { return metadonnees; }
}
