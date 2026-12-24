package ma.medvision.review.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Une revue = la vérification humaine du masque produit par UNE segmentation.
 * Créée automatiquement (EN_ATTENTE) à la réception de segmentation.terminee.
 */
@Entity
@Table(name = "revue")
public class Revue {

    @Id
    private UUID id;

    @Column(name = "segmentation_id", nullable = false, unique = true)
    private UUID segmentationId;

    @Column(name = "exam_id", nullable = false)
    private UUID examId;

    @Column(nullable = false, length = 10)
    private String modele;

    @Column(name = "masque_source_url", nullable = false, length = 1000)
    private String masqueSourceUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatutRevue statut;

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;

    @Column(name = "date_derniere_decision")
    private Instant dateDerniereDecision;

    /**
     * Verrouillage optimiste. Hibernate écrit « UPDATE revue ... WHERE id = ? AND verrou = ? »
     * puis augmente verrou de 1. Si un autre radiologue a modifié la revue entre-temps, aucune ligne
     * n'est touchée : Hibernate lève une exception et l'API répond 409 Conflict.
     */
    @Version
    @Column(nullable = false)
    private int verrou;

    @OneToMany(mappedBy = "revue", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("version ASC")
    private List<Decision> decisions = new ArrayList<>();

    protected Revue() {
        // pour JPA
    }

    public Revue(UUID segmentationId, UUID examId, String modele, String masqueSourceUrl) {
        this.id = UUID.randomUUID();
        this.segmentationId = segmentationId;
        this.examId = examId;
        this.modele = modele;
        this.masqueSourceUrl = masqueSourceUrl;
        this.statut = StatutRevue.EN_ATTENTE;
        this.dateCreation = Instant.now();
    }

    /** Ajoute la décision suivante (version n+1) et met à jour le statut de la revue. */
    public Decision ajouterDecision(TypeDecision type, String commentaire, UUID auteurId) {
        int version = decisions.size() + 1;
        Decision decision = new Decision(this, type, commentaire, auteurId, version);
        decisions.add(decision);
        statut = type.statutRevue();
        dateDerniereDecision = decision.getDate();
        return decision;
    }

    public Optional<Decision> derniereDecision() {
        return decisions.stream().max(Comparator.comparingInt(Decision::getVersion));
    }

    public UUID getId() { return id; }
    public UUID getSegmentationId() { return segmentationId; }
    public UUID getExamId() { return examId; }
    public String getModele() { return modele; }
    public String getMasqueSourceUrl() { return masqueSourceUrl; }
    public StatutRevue getStatut() { return statut; }
    public Instant getDateCreation() { return dateCreation; }
    public Instant getDateDerniereDecision() { return dateDerniereDecision; }
    public int getVerrou() { return verrou; }
    public List<Decision> getDecisions() { return decisions; }
}
