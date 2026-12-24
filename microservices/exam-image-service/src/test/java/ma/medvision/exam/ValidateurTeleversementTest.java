package ma.medvision.exam;

import ma.medvision.exam.config.TeleversementProperties;
import ma.medvision.exam.exception.MetadonneeIdentifianteException;
import ma.medvision.exam.service.ValidateurTeleversement;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Test unitaire pur (sans Spring, sans Docker) : très rapide. */
class ValidateurTeleversementTest {

    private final ValidateurTeleversement validateur = new ValidateurTeleversement(new TeleversementProperties(10_485_760));

    @ParameterizedTest
    @ValueSource(strings = {"nom", "NOM", "Prénom", "prenom", "date_de_naissance", "Date de naissance",
            "dateNaissance", "numéro de dossier", "numero-dossier", "N° dossier"})
    void refuseLesClesIdentifiantes(String cle) {
        assertThatThrownBy(() -> validateur.verifierMetadonnees(Map.of(cle, "x")))
                .isInstanceOf(MetadonneeIdentifianteException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"site", "appareil", "nombre de lesions", "taille_lesion_mm", "nomenclature"})
    void accepteLesClesNeutres(String cle) {
        assertThatCode(() -> validateur.verifierMetadonnees(Map.of(cle, "x"))).doesNotThrowAnyException();
    }
}
