package ma.medvision.exam.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/** L'image elle-même est dans MinIO ; la base garde sa clé d'objet et ses informations. */
@Entity
@Table(name = "image")
public class Image {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "examen_id", nullable = false, unique = true)
    private Examen examen;

    @Column(name = "object_key", nullable = false)
    private String objectKey;

    @Column(name = "nom_fichier", nullable = false)
    private String nomFichier;

    @Column(name = "type_mime", nullable = false, length = 30)
    private String typeMime;

    @Column(name = "taille_octets", nullable = false)
    private long tailleOctets;

    @Column(nullable = false)
    private int largeur;

    @Column(nullable = false)
    private int hauteur;

    @JdbcTypeCode(SqlTypes.CHAR)       // colonne char(64) : une empreinte a toujours 64 caractères
    @Column(name = "empreinte_sha256", nullable = false, length = 64)
    private String empreinteSha256;

    protected Image() {
        // pour JPA
    }

    public Image(String objectKey, String nomFichier, String typeMime, long tailleOctets,
                 int largeur, int hauteur, String empreinteSha256) {
        this.id = UUID.randomUUID();
        this.objectKey = objectKey;
        this.nomFichier = nomFichier;
        this.typeMime = typeMime;
        this.tailleOctets = tailleOctets;
        this.largeur = largeur;
        this.hauteur = hauteur;
        this.empreinteSha256 = empreinteSha256;
    }

    void setExamen(Examen examen) { this.examen = examen; }

    public UUID getId() { return id; }
    public Examen getExamen() { return examen; }
    public String getObjectKey() { return objectKey; }
    public String getNomFichier() { return nomFichier; }
    public String getTypeMime() { return typeMime; }
    public long getTailleOctets() { return tailleOctets; }
    public int getLargeur() { return largeur; }
    public int getHauteur() { return hauteur; }
    public String getEmpreinteSha256() { return empreinteSha256; }
}
