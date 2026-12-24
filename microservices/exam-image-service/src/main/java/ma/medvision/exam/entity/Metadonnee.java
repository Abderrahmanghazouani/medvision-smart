package ma.medvision.exam.entity;

import jakarta.persistence.*;

/** Une paire clé / valeur libre et FICTIVE (aucune donnée qui identifie un patient). */
@Entity
@Table(name = "metadonnee")
public class Metadonnee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // bigserial côté PostgreSQL
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "examen_id", nullable = false)
    private Examen examen;

    @Column(nullable = false, length = 50)
    private String cle;

    @Column(length = 255)
    private String valeur;

    protected Metadonnee() {
        // pour JPA
    }

    Metadonnee(Examen examen, String cle, String valeur) {
        this.examen = examen;
        this.cle = cle;
        this.valeur = valeur;
    }

    public Long getId() { return id; }
    public String getCle() { return cle; }
    public String getValeur() { return valeur; }
}
