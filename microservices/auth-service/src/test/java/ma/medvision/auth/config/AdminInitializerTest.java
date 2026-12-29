package ma.medvision.auth.config;

import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.repository.RoleRepository;
import ma.medvision.auth.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Création du premier administrateur au démarrage (variables ADMIN_EMAIL / ADMIN_PASSWORD). */
class AdminInitializerTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final PasswordEncoder encodeur = mock(PasswordEncoder.class);

    @Test
    void neFaitRienSiUnAdminExisteDeja() {
        when(utilisateurs.existsByRoles_Nom(NomRole.ADMIN)).thenReturn(true);
        new AdminInitializer(utilisateurs, roles, encodeur, "admin@x.ma", "secret").run(null);
        verify(utilisateurs, never()).save(any());
    }

    @Test
    void neFaitRienSansVariablesDEnvironnement() {
        new AdminInitializer(utilisateurs, roles, encodeur, "", "").run(null);
        new AdminInitializer(utilisateurs, roles, encodeur, "admin@x.ma", " ").run(null);
        verify(utilisateurs, never()).save(any());
    }

    @Test
    void creeLAdminAvecMotDePasseHache() {
        when(roles.findByNomIn(List.of(NomRole.ADMIN))).thenReturn(List.of(new Role(NomRole.ADMIN)));
        when(encodeur.encode("secret")).thenReturn("$2a$hache");
        new AdminInitializer(utilisateurs, roles, encodeur, "admin@x.ma", "secret").run(null);

        ArgumentCaptor<Utilisateur> cree = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurs).save(cree.capture());
        assertThat(cree.getValue().getEmail()).isEqualTo("admin@x.ma");
        assertThat(cree.getValue().getRoles()).extracting(r -> r.getNom()).containsExactly(NomRole.ADMIN);
    }
}
