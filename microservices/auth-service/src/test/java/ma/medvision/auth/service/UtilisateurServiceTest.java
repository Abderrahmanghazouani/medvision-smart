package ma.medvision.auth.service;

import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.exception.ActionSurSoiInterditeException;
import ma.medvision.auth.repository.RoleRepository;
import ma.medvision.auth.repository.UtilisateurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Un administrateur ne peut pas se désactiver ni retirer son propre rôle ADMIN. */
class UtilisateurServiceTest {

    private UtilisateurRepository utilisateurs;
    private RoleRepository roles;
    private JetonRafraichissementService jetons;
    private UtilisateurService service;
    private Utilisateur admin;
    private Utilisateur radiologue;

    @BeforeEach
    void preparer() {
        utilisateurs = mock(UtilisateurRepository.class);
        roles = mock(RoleRepository.class);
        jetons = mock(JetonRafraichissementService.class);
        service = new UtilisateurService(utilisateurs, roles, new BCryptPasswordEncoder(4), jetons);
        admin = new Utilisateur("admin@test.ma", "x", "Admin", Set.of(new Role(NomRole.ADMIN)));
        radiologue = new Utilisateur("radio@test.ma", "x", "Radio", Set.of(new Role(NomRole.RADIOLOGUE)));
        when(utilisateurs.findById(admin.getId())).thenReturn(Optional.of(admin));
        when(utilisateurs.findById(radiologue.getId())).thenReturn(Optional.of(radiologue));
        when(roles.findByNomIn(any())).thenReturn(List.of(new Role(NomRole.RADIOLOGUE)));
    }

    @Test
    void unAdminNePeutPasSeDesactiver() {
        assertThatThrownBy(() -> service.changerStatut(admin.getId(), false, admin.getId()))
                .isInstanceOf(ActionSurSoiInterditeException.class);
        verifyNoInteractions(jetons);
    }

    @Test
    void unAdminPeutDesactiverUnAutreCompte() {
        assertThat(service.changerStatut(radiologue.getId(), false, admin.getId()).actif()).isFalse();
        verify(jetons).revoquerTous(radiologue);
    }

    @Test
    void unAdminNePeutPasRetirerSonPropreRoleAdmin() {
        assertThatThrownBy(() -> service.changerRoles(admin.getId(), Set.of(NomRole.RADIOLOGUE), admin.getId()))
                .isInstanceOf(ActionSurSoiInterditeException.class);
    }

    @Test
    void unAdminPeutChangerLesRolesDUnAutreCompte() {
        service.changerRoles(radiologue.getId(), Set.of(NomRole.RADIOLOGUE), admin.getId());
        verify(roles).findByNomIn(Set.of(NomRole.RADIOLOGUE));
    }
}
