package ma.medvision.commons.security;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests unitaires du code commun : lecture des en-têtes, contrôle des rôles, paramètre Utilisateur. */
class SecuriteCommuneTest {

    private static final String ID = "11111111-1111-1111-1111-111111111111";

    /** Faux contrôleur : une méthode protégée, une méthode libre. */
    static class FauxControleur {
        @RolesAutorises(Role.ADMIN)
        public void reserveeAdmin(Utilisateur utilisateur) {
            // vide : seule l'annotation compte
        }

        public void libre(String texte) {
            // vide
        }
    }

    private static MockHttpServletRequest requete(String id, String roles) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        if (id != null) {
            r.addHeader(EntetesUtilisateur.X_USER_ID, id);
        }
        if (roles != null) {
            r.addHeader(EntetesUtilisateur.X_USER_ROLES, roles);
        }
        return r;
    }

    private static HandlerMethod methode(String nom, Class<?> type) throws NoSuchMethodException {
        return new HandlerMethod(new FauxControleur(), FauxControleur.class.getMethod(nom, type));
    }

    // ---------- EntetesUtilisateur ----------

    @Test
    void litIdentiteEtRoles() {
        Utilisateur u = EntetesUtilisateur.lire(requete(" " + ID + " ", "ROLE_ADMIN, radiologue,INCONNU"));
        assertThat(u.id()).isEqualTo(UUID.fromString(ID));
        assertThat(u.roles()).containsExactlyInAnyOrder(Role.ADMIN, Role.RADIOLOGUE);
        assertThat(u.a(Role.ADMIN)).isTrue();
    }

    @Test
    void sansRolesDonneEnsembleVide() {
        assertThat(EntetesUtilisateur.lire(requete(ID, null)).roles()).isEmpty();
    }

    @Test
    void idAbsentOuVideOuInvalideDonne401() {
        assertThatThrownBy(() -> EntetesUtilisateur.lire(requete(null, "ADMIN")))
                .isInstanceOf(NonAuthentifieException.class).hasMessageContaining("absent");
        assertThatThrownBy(() -> EntetesUtilisateur.lire(requete("  ", "ADMIN")))
                .isInstanceOf(NonAuthentifieException.class);
        assertThatThrownBy(() -> EntetesUtilisateur.lire(requete("pas-un-uuid", "ADMIN")))
                .isInstanceOf(NonAuthentifieException.class).hasMessageContaining("invalide");
    }

    // ---------- ControleRolesInterceptor ----------

    private final ControleRolesInterceptor intercepteur = new ControleRolesInterceptor();

    @Test
    void laissePasserCeQuiNestPasUneMethodeDeControleur() {
        assertThat(intercepteur.preHandle(requete(null, null), new MockHttpServletResponse(), new Object())).isTrue();
    }

    @Test
    void laissePasserUneMethodeSansAnnotation() throws Exception {
        assertThat(intercepteur.preHandle(requete(null, null), new MockHttpServletResponse(),
                methode("libre", String.class))).isTrue();
    }

    @Test
    void accepteLeBonRoleEtRangeLUtilisateur() throws Exception {
        MockHttpServletRequest r = requete(ID, "ADMIN");
        assertThat(intercepteur.preHandle(r, new MockHttpServletResponse(),
                methode("reserveeAdmin", Utilisateur.class))).isTrue();
        assertThat(r.getAttribute(EntetesUtilisateur.ATTRIBUT)).isInstanceOf(Utilisateur.class);
    }

    @Test
    void refuseUnRoleInsuffisantAvec403() throws Exception {
        HandlerMethod m = methode("reserveeAdmin", Utilisateur.class);
        MockHttpServletRequest r = requete(ID, "RADIOLOGUE");
        MockHttpServletResponse rep = new MockHttpServletResponse();
        assertThatThrownBy(() -> intercepteur.preHandle(r, rep, m))
                .isInstanceOf(AccesRefuseException.class).hasMessageContaining("ADMIN");
    }

    // ---------- UtilisateurArgumentResolver ----------

    private final UtilisateurArgumentResolver resolver = new UtilisateurArgumentResolver();

    @Test
    void supporteSeulementLeTypeUtilisateur() throws Exception {
        Method admin = FauxControleur.class.getMethod("reserveeAdmin", Utilisateur.class);
        Method libre = FauxControleur.class.getMethod("libre", String.class);
        assertThat(resolver.supportsParameter(new MethodParameter(admin, 0))).isTrue();
        assertThat(resolver.supportsParameter(new MethodParameter(libre, 0))).isFalse();
    }

    @Test
    void reprendLUtilisateurDejaLuParLIntercepteur() {
        Utilisateur deja = new Utilisateur(UUID.randomUUID(), Set.of(Role.ADMIN));
        MockHttpServletRequest r = requete(null, null);
        r.setAttribute(EntetesUtilisateur.ATTRIBUT, deja);
        assertThat(resolver.resolveArgument(null, null, new ServletWebRequest(r), null)).isSameAs(deja);
    }

    @Test
    void sinonLitLesEntetes() {
        Object u = resolver.resolveArgument(null, null, new ServletWebRequest(requete(ID, "RADIOLOGUE")), null);
        assertThat(((Utilisateur) u).roles()).containsExactly(Role.RADIOLOGUE);
    }
}
