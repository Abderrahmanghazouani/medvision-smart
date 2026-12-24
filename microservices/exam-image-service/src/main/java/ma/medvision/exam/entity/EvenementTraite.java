package ma.medvision.exam.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Trace des événements RabbitMQ déjà traités.
 * Si le même eventId arrive deux fois, le second est ignoré (consommateur idempotent).
 */
@Entity
@Table(name = "evenement_traite")
public class EvenementTraite {

    @Id
    @Column(name = "event_id")
    private UUID eventId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(name = "date_traitement", nullable = false)
    private Instant dateTraitement;

    protected EvenementTraite() {
        // pour JPA
    }

    public EvenementTraite(UUID eventId, String type) {
        this.eventId = eventId;
        this.type = type;
        this.dateTraitement = Instant.now();
    }

    public UUID getEventId() { return eventId; }
    public String getType() { return type; }
    public Instant getDateTraitement() { return dateTraitement; }
}
