package ma.medvision.exam.repository;

import ma.medvision.exam.entity.Examen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

/** Spring Data écrit le SQL à notre place ; JpaSpecificationExecutor servira aux filtres de la liste. */
public interface ExamenRepository extends JpaRepository<Examen, UUID>, JpaSpecificationExecutor<Examen> {

    boolean existsByReference(String reference);
}
