package ma.medvision.review.service;

import ma.medvision.review.config.RabbitConfig;
import ma.medvision.review.entity.Decision;
import ma.medvision.review.entity.Revue;
import ma.medvision.review.entity.TypeDecision;
import ma.medvision.review.exception.ConflitRevueException;
import ma.medvision.review.exception.DecisionInvalideException;
import ma.medvision.review.exception.RevueIntrouvableException;
import ma.medvision.review.messaging.MasqueValideEvent;
import ma.medvision.review.messaging.PublicateurEvenements;
import ma.medvision.review.repository.RevueRepository;
import ma.medvision.review.storage.StockageMasques;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** UC-03 Statuer sur un masque. */
@Service
public class DecisionService {

    private static final Logger log = LoggerFactory.getLogger(DecisionService.class);

    private final RevueRepository revues;
    private final StockageMasques stockage;
    private final ValidateurMasque validateur;
    private final PublicateurEvenements publicateur;

    public DecisionService(RevueRepository revues, StockageMasques stockage, ValidateurMasque validateur,
                           PublicateurEvenements publicateur) {
        this.revues = revues;
        this.stockage = stockage;
        this.validateur = validateur;
        this.publicateur = publicateur;
    }

    /**
     * @param verrouAttendu le verrou lu par le radiologue quand il a ouvert la revue (facultatif).
     *                      S'il ne correspond plus, quelqu'un a décidé entre-temps : 409.
     */
    @Transactional
    public Decision decider(UUID revueId, TypeDecision type, String commentaire, byte[] masqueCorrige,
                            Integer verrouAttendu, UUID auteurId, String correlationId) {
        Revue revue = revues.findById(revueId).orElseThrow(() -> new RevueIntrouvableException(revueId));

        if (verrouAttendu != null && verrouAttendu != revue.getVerrou()) {
            throw new ConflitRevueException("La revue a été modifiée depuis son ouverture (verrou "
                    + verrouAttendu + " au lieu de " + revue.getVerrou() + ") : rechargez-la");
        }
        boolean avecMasque = masqueCorrige != null && masqueCorrige.length > 0;
        if (type == TypeDecision.CORRIGER && !avecMasque) {
            throw new DecisionInvalideException("Une décision CORRIGER doit être accompagnée du masque corrigé");
        }
        if (type != TypeDecision.CORRIGER && avecMasque) {
            throw new DecisionInvalideException("Un masque corrigé n'est accepté qu'avec la décision CORRIGER");
        }

        Decision decision = revue.ajouterDecision(type, commentaire, auteurId);

        String objectKey = null;
        if (type == TypeDecision.CORRIGER) {
            ValidateurMasque.MasqueVerifie verifie = validateur.verifier(masqueCorrige);
            objectKey = revue.getId() + "-v" + decision.getVersion() + ".png";   // ex. c5e8...-v1.png
            stockage.deposer(objectKey, masqueCorrige);
            String cle = objectKey;
            Transactions.apresAnnulation(() -> stockage.supprimer(cle));
            decision.attacherMasque(objectKey, verifie.largeur(), verifie.hauteur());
        }

        // saveAndFlush : l'UPDATE ... WHERE verrou = ? part maintenant. Si un autre radiologue
        // a enregistré une décision entre-temps, Hibernate lève une exception -> 409.
        revues.saveAndFlush(revue);

        if (type.publieMasqueValide()) {
            String url = objectKey != null ? stockage.urlSignee(objectKey) : revue.getMasqueSourceUrl();
            MasqueValideEvent evt = new MasqueValideEvent(UUID.randomUUID(), RabbitConfig.CLE_MASQUE_VALIDE,
                    Instant.now(), correlationId != null ? correlationId : UUID.randomUUID().toString(),
                    revue.getId(), revue.getSegmentationId(), revue.getExamId(), type.name(),
                    decision.getVersion(), auteurId, url);
            // Publication APRÈS le commit (dossier de conception, garanties de livraison)
            Transactions.apresValidation(() -> {
                try {
                    publicateur.publierMasqueValide(evt);
                } catch (RuntimeException e) {
                    // La décision est enregistrée ; l'événement est perdu. Une table « outbox » réglerait ce cas.
                    log.error("masque.valide NON publié pour la revue {} : {}", revue.getId(), e.getMessage());
                }
            });
        }
        return decision;
    }
}
