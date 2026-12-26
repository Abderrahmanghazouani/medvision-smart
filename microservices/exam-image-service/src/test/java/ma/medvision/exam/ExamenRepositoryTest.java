package ma.medvision.exam;

import ma.medvision.exam.entity.*;
import ma.medvision.exam.repository.ExamenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Teste la couche base de données seule, sur un vrai PostgreSQL. */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfig.class)
class ExamenRepositoryTest {

    @Autowired
    ExamenRepository repository;

    private Examen nouvelExamen(String reference) {
        Examen examen = new Examen(reference, JeuDonnees.BUSI, Modalite.ECHOGRAPHIE, UUID.randomUUID());
        examen.attacherImage(new Image("images/" + examen.getId() + ".png", "benign (1).png",
                "image/png", 12_345, 562, 471, "a".repeat(64)));
        examen.ajouterMetadonnee("site", "sein gauche");
        return examen;
    }

    @Test
    void enregistreUnExamenAvecSonImageEtSesMetadonnees() {
        Examen examen = repository.saveAndFlush(nouvelExamen("EX-0001"));

        Examen relu = repository.findById(examen.getId()).orElseThrow();
        assertThat(relu.getStatut()).isEqualTo(StatutExamen.CREE);
        assertThat(relu.getImage().getLargeur()).isEqualTo(562);
        assertThat(relu.getMetadonnees()).extracting(Metadonnee::getCle).containsExactly("site");
        assertThat(repository.existsByReference("EX-0001")).isTrue();
    }

    @Test
    void refuseDeuxExamensAvecLaMemeReference() {
        repository.saveAndFlush(nouvelExamen("EX-0002"));

        assertThatThrownBy(() -> repository.saveAndFlush(nouvelExamen("EX-0002")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
