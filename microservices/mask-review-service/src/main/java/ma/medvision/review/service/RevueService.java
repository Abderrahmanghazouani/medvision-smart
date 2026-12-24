package ma.medvision.review.service;

import ma.medvision.review.config.RabbitConfig;
import ma.medvision.review.entity.*;
import ma.medvision.review.exception.ConflitRevueException;
import ma.medvision.review.exception.RevueIntrouvableException;
import ma.medvision.review.messaging.SegmentationTermineeEvent;
import ma.medvision.review.repository.EvenementTraiteRepository;
import ma.medvision.review.repository.RevueRepository;
import ma.medvision.review.storage.SourceMasques;
import ma.medvision.review.storage.StockageMasques;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Création et lecture des revues. */
@Service
public class RevueService {

    private static final Logger log = LoggerFactory.getLogger(RevueService.class);

    private final RevueRepository revues;
    private final EvenementTraiteRepository traites;
    private final StockageMasques stockage;
    private final SourceMasques sources;

    public RevueService(RevueRepository revues, EvenementTraiteRepository traites,
                        StockageMasques stockage, SourceMasques sources) {
        this.revues = revues;
        this.traites = traites;
        this.stockage = stockage;
        this.sources = sources;
    }

    /**
     * segmentation.terminee -> revue EN_ATTENTE.
     * Deux protections contre les doublons : evenement_traite (même eventId)
     * et l'unicité de segmentation_id (même segmentation publiée deux fois).
     */
    @Transactional
    public void creerDepuisEvenement(SegmentationTermineeEvent evt) {
        if (evt.eventId() == null || evt.segmentationId() == null || evt.examId() == null
                || evt.modele() == null || evt.maskUrl() == null) {
            throw new IllegalArgumentException("segmentation.terminee incomplet : il partira dans la DLQ");
        }
        if (traites.existsById(evt.eventId())) {
            log.info("Événement {} déjà traité : ignoré", evt.eventId());
            return;
        }
        if (revues.existsBySegmentationId(evt.segmentationId())) {
            log.info("Une revue existe déjà pour la segmentation {} : ignoré", evt.segmentationId());
        } else {
            revues.save(new Revue(evt.segmentationId(), evt.examId(), evt.modele(), evt.maskUrl()));
            log.info("Revue EN_ATTENTE créée pour la segmentation {} (examen {})", evt.segmentationId(), evt.examId());
        }
        traites.save(new EvenementTraite(evt.eventId(), RabbitConfig.CLE_SEGMENTATION_TERMINEE));
    }

    @Transactional(readOnly = true)
    public Page<Revue> lister(StatutRevue statut, UUID examId, Pageable pageable) {
        Page<Revue> page = revues.rechercher(statut, examId, pageable);
        page.forEach(r -> r.getDecisions().size());   // charge les décisions pendant la transaction
        return page;
    }

    @Transactional(readOnly = true)
    public Revue lire(UUID id) {
        Revue revue = revues.findById(id).orElseThrow(() -> new RevueIntrouvableException(id));
        revue.getDecisions().forEach(d -> d.getMasqueCorrige());
        return revue;
    }

    @Transactional(readOnly = true)
    public List<Decision> historique(UUID id) {
        return lire(id).getDecisions();
    }

    /**
     * Le masque validé : le masque corrigé (CORRIGEE) ou celui de l'IA (VALIDEE).
     * 409 tant qu'aucun masque n'est validé (EN_ATTENTE ou REJETEE).
     */
    @Transactional(readOnly = true)
    public byte[] masqueValide(UUID id) {
        Revue revue = lire(id);
        return switch (revue.getStatut()) {
            case CORRIGEE -> stockage.lire(revue.derniereDecision().orElseThrow().getMasqueCorrige().getObjectKey());
            case VALIDEE -> sources.lire(revue.getMasqueSourceUrl());
            case EN_ATTENTE, REJETEE -> throw new ConflitRevueException(
                    "Aucun masque validé pour cette revue (statut " + revue.getStatut() + ")");
        };
    }
}
