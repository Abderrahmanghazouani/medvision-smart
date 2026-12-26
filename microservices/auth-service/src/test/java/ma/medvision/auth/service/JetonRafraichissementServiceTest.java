package ma.medvision.auth.service;

import ma.medvision.auth.config.SecurityProperties;
import ma.medvision.auth.entity.JetonRafraichissement;
import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.exception.JetonInvalideException;
import ma.medvision.auth.repository.JetonRafraichissementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class JetonRafraichissementServiceTest {

    private JetonRafraichissementRepository repository;
    private JetonRafraichissementService service;
    private Utilisateur utilisateur;

    @BeforeEach
    void preparer() {
        repository = mock(JetonRafraichissementRepository.class);
        service = new JetonRafraichissementService(repository, new SecurityProperties(
                "medvision-auth", Duration.ofMinutes(15), Duration.ofDays(7), 5, Duration.ofMinutes(15)));
        utilisateur = new Utilisateur("radio@medvision.ma", "hash", "Dr Radio", Set.of(new Role(NomRole.RADIOLOGUE)));
    }

    @Test
    void leJetonEnClairNestJamaisStocke() {
        String valeur = service.creer(utilisateur);

        ArgumentCaptor<JetonRafraichissement> capture = ArgumentCaptor.forClass(JetonRafraichissement.class);
        verify(repository).save(capture.capture());
        assertThat(capture.getValue().getValeurHash())
                .isNotEqualTo(valeur)
                .isEqualTo(JetonRafraichissementService.hacher(valeur))
                .hasSize(64);                                        // SHA-256 en hexadécimal
        assertThat(capture.getValue().getExpiration()).isAfter(Instant.now().plus(Duration.ofDays(6)));
    }

    @Test
    void unJetonEstAUsageUnique() {
        JetonRafraichissement jeton = new JetonRafraichissement(utilisateur, JetonRafraichissementService.hacher("abc"),
                Instant.now().plus(Duration.ofDays(1)));
        when(repository.findByValeurHash(JetonRafraichissementService.hacher("abc"))).thenReturn(Optional.of(jeton));

        assertThat(service.consommer("abc")).isSameAs(utilisateur);
        assertThat(jeton.isRevoque()).isTrue();
    }

    @Test
    void reutiliserUnJetonRevoqueRevoqueTousLesJetons() {
        JetonRafraichissement jeton = new JetonRafraichissement(utilisateur, JetonRafraichissementService.hacher("abc"),
                Instant.now().plus(Duration.ofDays(1)));
        jeton.revoquer();
        when(repository.findByValeurHash(JetonRafraichissementService.hacher("abc"))).thenReturn(Optional.of(jeton));

        assertThatThrownBy(() -> service.consommer("abc")).isInstanceOf(JetonInvalideException.class);
        verify(repository).revoquerTous(utilisateur.getId());
    }

    @Test
    void unJetonExpireEstRefuse() {
        JetonRafraichissement jeton = new JetonRafraichissement(utilisateur, JetonRafraichissementService.hacher("abc"),
                Instant.now().minusSeconds(1));
        when(repository.findByValeurHash(JetonRafraichissementService.hacher("abc"))).thenReturn(Optional.of(jeton));

        assertThatThrownBy(() -> service.consommer("abc")).isInstanceOf(JetonInvalideException.class);
    }

    @Test
    void unJetonInconnuEstRefuse() {
        when(repository.findByValeurHash(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.consommer("inconnu")).isInstanceOf(JetonInvalideException.class);
    }
}
