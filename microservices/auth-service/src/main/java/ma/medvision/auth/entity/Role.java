package ma.medvision.auth.entity;

import jakarta.persistence.*;

/** Table "role" : données de référence insérées par la migration V1. */
@Entity
@Table(name = "role")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)          // stocké en texte ("ADMIN"), pas en numéro
    @Column(nullable = false, unique = true, length = 20)
    private NomRole nom;

    protected Role() {                    // constructeur vide exigé par JPA
    }

    public Role(NomRole nom) {
        this.nom = nom;
    }

    public Long getId() { return id; }
    public NomRole getNom() { return nom; }
}
