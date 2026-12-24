package ma.medvision.exam.repository;

import ma.medvision.exam.entity.EvenementTraite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EvenementTraiteRepository extends JpaRepository<EvenementTraite, UUID> {
}
