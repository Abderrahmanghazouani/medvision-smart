package ma.medvision.review.repository;

import ma.medvision.review.entity.EvenementTraite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EvenementTraiteRepository extends JpaRepository<EvenementTraite, UUID> {
}
