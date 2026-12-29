package ma.medvision.exam.service;

import ma.medvision.exam.dto.ExamenCreationDTO;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.Image;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.StatutExamen;
import ma.medvision.exam.exception.ExamenIntrouvableException;
import ma.medvision.exam.repository.ExamenRepository;
import ma.medvision.exam.repository.ExamenSpecifications;
import ma.medvision.commons.security.AccesRefuseException;
import ma.medvision.commons.security.Role;
import ma.medvision.commons.security.Utilisateur;
import ma.medvision.exam.storage.StockageImages;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Objects;
import java.util.HexFormat;
import java.util.UUID;

/** La logique métier d'exam-image-service. Le contrôleur ne fait que l'appeler. */
@Service
public class ExamenService {

    /** Fuseau du projet : l'année de la référence EX-AAAA-… ne dépend pas du fuseau du serveur. */
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final ExamenRepository repository;
    private final StockageImages stockage;
    private final ValidateurTeleversement validateur;

    public ExamenService(ExamenRepository repository, StockageImages stockage, ValidateurTeleversement validateur) {
        this.repository = repository;
        this.stockage = stockage;
        this.validateur = validateur;
    }

    /**
     * UC-01 Téléverser un examen.
     * 1) on vérifie tout ; 2) on range l'image dans MinIO ; 3) on enregistre l'examen (statut CREE).
     * Si l'enregistrement en base échoue, on retire l'image de MinIO : pas de fichier orphelin.
     */
    @Transactional
    public Examen creer(ExamenCreationDTO dto, byte[] contenu, String nomFichier, UUID creePar) {
        ValidateurTeleversement.ImageVerifiee verifiee = validateur.verifierImage(contenu);
        validateur.verifierMetadonnees(dto.metadonnees());

        String reference = "EX-%d-%06d".formatted(Year.now(FUSEAU).getValue(), repository.prochainNumero());
        Examen examen = new Examen(reference, dto.jeuDonnees(), dto.modalite(), creePar);
        examen.setDateExamen(dto.dateExamen());
        examen.setCommentaire(dto.commentaire());
        if (dto.metadonnees() != null) {
            dto.metadonnees().forEach(examen::ajouterMetadonnee);
        }

        String objectKey = examen.getId() + "." + verifiee.extension();
        examen.attacherImage(new Image(objectKey, nomFichierSur(nomFichier), verifiee.typeMime(), contenu.length,
                verifiee.largeur(), verifiee.hauteur(), sha256(contenu)));

        stockage.deposer(objectKey, contenu, verifiee.typeMime());
        apresAnnulation(() -> stockage.supprimer(objectKey));   // compensation si la transaction échoue
        return repository.saveAndFlush(examen);
    }

    @Transactional(readOnly = true)
    public Page<Examen> lister(JeuDonnees jeu, StatutExamen statut, LocalDate du, LocalDate au, Pageable pageable) {
        return repository.findAll(ExamenSpecifications.filtres(jeu, statut, du, au), pageable);
    }

    @Transactional(readOnly = true)
    public Examen lire(UUID id) {
        Examen examen = repository.findById(id).orElseThrow(() -> new ExamenIntrouvableException(id));
        Hibernate.initialize(examen.getMetadonnees());   // charge les métadonnées pendant que la transaction est ouverte
        examen.getImage().getLargeur();
        return examen;
    }

    /** Contenu de l'image (pour GET /exams/{id}/image et, plus tard, pour le serveur gRPC). */
    @Transactional(readOnly = true)
    public ImageLue lireImage(UUID id) {
        Examen examen = lire(id);
        Image image = examen.getImage();
        return new ImageLue(examen, image.getTypeMime(), stockage.lire(image.getObjectKey()));
    }

    public record ImageLue(Examen examen, String typeMime, byte[] contenu) {

        @Override
        public boolean equals(Object o) {
            return o instanceof ImageLue autre
                    && Objects.equals(examen, autre.examen)
                    && Objects.equals(typeMime, autre.typeMime)
                    && Arrays.equals(contenu, autre.contenu);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(examen, typeMime) + Arrays.hashCode(contenu);
        }

        @Override
        public String toString() {
            return "ImageLue[typeMime=" + typeMime + ", contenu=" + (contenu == null ? 0 : contenu.length) + " octets]";
        }
    }

    /**
     * BF-06 : le radiologue supprime un examen QU'IL a créé ; un ADMIN peut supprimer n'importe lequel.
     * L'image est effacée de MinIO une fois la suppression validée en base.
     */
    @Transactional
    public void supprimer(UUID id, Utilisateur demandeur) {
        Examen examen = repository.findById(id).orElseThrow(() -> new ExamenIntrouvableException(id));
        if (!demandeur.a(Role.ADMIN) && !examen.getCreePar().equals(demandeur.id())) {
            throw new AccesRefuseException("Seul le radiologue qui a créé l'examen, ou un administrateur, peut le supprimer");
        }
        String objectKey = examen.getImage().getObjectKey();
        repository.delete(examen);
        apresValidation(() -> stockage.supprimer(objectKey));
    }

    // ---------- utilitaires ----------

    private static void apresValidation(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private static void apresAnnulation(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    action.run();
                }
            }
        });
    }

    private static String nomFichierSur(String nom) {
        if (nom == null || nom.isBlank()) {
            return "image";
        }
        String court = nom.replaceAll("[\\\\/]", "_");   // pas de chemin, seulement le nom
        return court.length() > 255 ? court.substring(0, 255) : court;
    }

    private static String sha256(byte[] contenu) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenu));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
