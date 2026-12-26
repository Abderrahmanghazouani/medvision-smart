package ma.medvision.exam.repository;

import ma.medvision.exam.entity.Examen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

/** Spring Data écrit le SQL à notre place ; JpaSpecificationExecutor sert aux filtres de la liste. */
public interface ExamenRepository extends JpaRepository<Examen, UUID>, JpaSpecificationExecutor<Examen> {

    boolean existsByReference(String reference);

    /** Prochain numéro de la séquence créée par la migration V2. */
    @Query(value = "SELECT nextval('examen_reference_seq')", nativeQuery = true)
    long prochainNumero();
}
