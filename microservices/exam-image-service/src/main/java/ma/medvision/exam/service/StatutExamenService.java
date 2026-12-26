package ma.medvision.exam.service;

import ma.medvision.exam.entity.EvenementTraite;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.StatutExamen;
import ma.medvision.exam.repository.EvenementTraiteRepository;
import ma.medvision.exam.repository.ExamenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Fait avancer le statut d'un examen quand un événement arrive.
 * Idempotent : un eventId déjà présent dans evenement_traite est ignoré.
 */
@Service
public class StatutExamenService {

    private static final Logger log = LoggerFactory.getLogger(StatutExamenService.class);

    private final ExamenRepository examens;
    private final EvenementTraiteRepository traites;

    public StatutExamenService(ExamenRepository examens, EvenementTraiteRepository traites) {
        this.examens = examens;
        this.traites = traites;
    }

    /** segmentation.terminee : CREE -> SEGMENTE. Un examen déjà VALIDE ne recule jamais. */
    @Transactional
    public void segmentationTerminee(UUID eventId, String type, UUID examId) {
        traiterUneFois(eventId, type, examId, examen -> {
            if (examen.getStatut() == StatutExamen.CREE) {
                examen.setStatut(StatutExamen.SEGMENTE);
            }
        });
    }

    /** masque.valide : -> VALIDE (même si segmentation.terminee n'est pas encore arrivé sur notre file). */
    @Transactional
    public void masqueValide(UUID eventId, String type, UUID examId) {
        traiterUneFois(eventId, type, examId, examen -> examen.setStatut(StatutExamen.VALIDE));
    }

    private void traiterUneFois(UUID eventId, String type, UUID examId, java.util.function.Consumer<Examen> changement) {
        if (eventId == null || examId == null) {
            // Message mal formé : l'exception fera partir le message vers la DLQ après les essais
            throw new IllegalArgumentException("Événement " + type + " sans eventId ou examId");
        }
        if (traites.existsById(eventId)) {
            log.info("Événement {} ({}) déjà traité : ignoré", eventId, type);
            return;
        }
        Optional<Examen> examen = examens.findById(examId);
        if (examen.isPresent()) {
            changement.accept(examen.get());
            log.info("Examen {} : statut {} après {}", examId, examen.get().getStatut(), type);
        } else {
            // L'examen a été supprimé entre-temps : rien à faire, et inutile de réessayer
            log.warn("Événement {} pour un examen inconnu {} : ignoré", type, examId);
        }
        traites.save(new EvenementTraite(eventId, type));
    }
}
