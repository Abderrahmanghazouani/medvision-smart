package ma.medvision.auth.service;

import ma.medvision.auth.config.SecurityProperties;
import ma.medvision.auth.dto.DemandeConnexion;
import ma.medvision.auth.dto.ReponseJetons;
import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.exception.CompteBloqueException;
import ma.medvision.auth.exception.IdentifiantsInvalidesException;
import ma.medvision.auth.repository.UtilisateurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Tests unitaires : pas de base, pas de Spring, les dépendances sont simulées (mocks). */
class AuthServiceTest {

    private final SecurityProperties proprietes = new SecurityProperties(
            "medvision-auth", Duration.ofMinutes(15), Duration.ofDays(7), 3, Duration.ofMinutes(15));
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);   // coût faible = test rapide

    private UtilisateurRepository utilisateurs;
    private JwtService jwtService;
    private JetonRafraichissementService jetons;
    private AuthService authService;
    private Utilisateur radiologue;

    @BeforeEach
    void preparer() {
        utilisateurs = mock(UtilisateurRepository.class);
        jwtService = mock(JwtService.class);
        jetons = mock(JetonRafraichissementService.class);
        authService = new AuthService(utilisateurs, passwordEncoder, jwtService, jetons, proprietes);

        radiologue = new Utilisateur("Radio@MedVision.ma", passwordEncoder.encode("secret123"),
                "Dr Radio", Set.of(new Role(NomRole.RADIOLOGUE)));
        when(utilisateurs.findByEmailIgnoreCase("radio@medvision.ma")).thenReturn(Optional.of(radiologue));
        when(jwtService.emettre(any())).thenReturn(
                new JwtService.JetonAcces("jwt-de-test", 900, List.of("RADIOLOGUE")));
        when(jetons.creer(any())).thenReturn("refresh-de-test");
    }

    @Test
    void connexionReussieRenvoieLesDeuxJetonsEtRemetLeCompteurAZero() {
        ReponseJetons reponse = authService.connecter(new DemandeConnexion("radio@medvision.ma", "secret123"));

        assertThat(reponse.accessToken()).isEqualTo("jwt-de-test");
        assertThat(reponse.refreshToken()).isEqualTo("refresh-de-test");
        assertThat(reponse.expiresIn()).isEqualTo(900);
        assertThat(reponse.roles()).containsExactly("RADIOLOGUE");
        assertThat(radiologue.getDerniereConnexion()).isNotNull();
        assertThat(radiologue.getEchecsConnexion()).isZero();
    }

    @Test
    void mauvaisMotDePasseRenvoie401EtIncrementeLeCompteur() {
        assertThatThrownBy(() -> authService.connecter(new DemandeConnexion("radio@medvision.ma", "faux")))
                .isInstanceOf(IdentifiantsInvalidesException.class);
        assertThat(radiologue.getEchecsConnexion()).isEqualTo(1);
        verify(jwtService, never()).emettre(any());
    }

    @Test
    void troisEchecsBloquentLeCompte() {
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> authService.connecter(new DemandeConnexion("radio@medvision.ma", "faux")))
                    .isInstanceOf(IdentifiantsInvalidesException.class);
        }
        // Même avec le bon mot de passe, le compte est maintenant bloqué : 423.
        assertThatThrownBy(() -> authService.connecter(new DemandeConnexion("radio@medvision.ma", "secret123")))
                .isInstanceOf(CompteBloqueException.class);
    }

    @Test
    void compteDesactiveRenvoie401MemeAvecLeBonMotDePasse() {
        radiologue.setActif(false);
        assertThatThrownBy(() -> authService.connecter(new DemandeConnexion("radio@medvision.ma", "secret123")))
                .isInstanceOf(IdentifiantsInvalidesException.class);
    }

    @Test
    void emailInconnuRenvoie401() {
        when(utilisateurs.findByEmailIgnoreCase("inconnu@medvision.ma")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.connecter(new DemandeConnexion("inconnu@medvision.ma", "x")))
                .isInstanceOf(IdentifiantsInvalidesException.class);
    }
}
