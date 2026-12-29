package ma.medvision.auth.web;

import ma.medvision.auth.config.SecurityConfig;
import ma.medvision.auth.controller.AuthController;
import ma.medvision.auth.controller.UtilisateurController;
import ma.medvision.auth.dto.ReponseJetons;
import ma.medvision.auth.dto.UtilisateurDto;
import ma.medvision.auth.exception.ActionSurSoiInterditeException;
import ma.medvision.auth.exception.CompteBloqueException;
import ma.medvision.auth.exception.EmailDejaUtiliseException;
import ma.medvision.auth.exception.GlobalExceptionHandler;
import ma.medvision.auth.exception.IdentifiantsInvalidesException;
import ma.medvision.auth.exception.JetonInvalideException;
import ma.medvision.auth.exception.UtilisateurIntrouvableException;
import ma.medvision.auth.service.AuthService;
import ma.medvision.auth.service.JwtService;
import ma.medvision.auth.service.UtilisateurService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Couche web d'auth-service sans base de données : contrôleurs, règles de SecurityConfig
 * (routes publiques, ADMIN pour /users) et format d'erreur ProblemDetail du GlobalExceptionHandler.
 * Le JwtDecoder est simulé : « Bearer admin » = un ADMIN, « Bearer radio » = un RADIOLOGUE.
 */
@WebMvcTest(controllers = {AuthController.class, UtilisateurController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AuthWebTest {

    private static final UUID ADMIN_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID CIBLE = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    @Autowired MockMvc mvc;
    @MockBean AuthService authService;
    @MockBean JwtService jwtService;
    @MockBean UtilisateurService utilisateurService;
    @MockBean JwtDecoder jwtDecoder;

    private static Jwt jwt(UUID sujet, String... roles) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject(sujet.toString())
                .claim("roles", List.of(roles)).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
    }

    private static UtilisateurDto dto(UUID id) {
        return new UtilisateurDto(id, "a@medvision.ma", "A", true, List.of("RADIOLOGUE"), Instant.EPOCH, null);
    }

    @BeforeEach
    void jetons() {
        when(jwtDecoder.decode("admin")).thenReturn(jwt(ADMIN_ID, "ADMIN"));
        when(jwtDecoder.decode("radio")).thenReturn(jwt(CIBLE, "RADIOLOGUE"));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder r, String corps) {
        return r.contentType(MediaType.APPLICATION_JSON).content(corps);
    }

    // ---------- routes publiques ----------

    @Test
    void loginRenvoieLesJetons() throws Exception {
        when(authService.connecter(any())).thenReturn(new ReponseJetons("acc", "ref", 900, List.of("ADMIN")));
        mvc.perform(json(post("/api/v1/auth/login"), "{\"email\":\"a@medvision.ma\",\"motDePasse\":\"secret\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("acc"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void loginInvalideDonne400AvecLeDetailDesChamps() throws Exception {
        mvc.perform(json(post("/api/v1/auth/login"), "{\"email\":\"pas-un-email\",\"motDePasse\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Requête invalide"))
                .andExpect(jsonPath("$.erreurs.email").exists())
                .andExpect(jsonPath("$.erreurs.motDePasse").exists());
    }

    @Test
    void mauvaisMotDePasseDonne401() throws Exception {
        when(authService.connecter(any())).thenThrow(new IdentifiantsInvalidesException());
        mvc.perform(json(post("/api/v1/auth/login"), "{\"email\":\"a@medvision.ma\",\"motDePasse\":\"faux\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Identifiants invalides"));
    }

    @Test
    void compteBloqueDonne423AvecLaDateDeFin() throws Exception {
        when(authService.connecter(any())).thenThrow(new CompteBloqueException(Instant.parse("2026-12-29T08:00:00Z")));
        mvc.perform(json(post("/api/v1/auth/login"), "{\"email\":\"a@medvision.ma\",\"motDePasse\":\"faux\"}"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.bloqueJusqua").exists());
    }

    @Test
    void refreshValideEtInvalide() throws Exception {
        when(authService.rafraichir("bon")).thenReturn(new ReponseJetons("acc2", "ref2", 900, List.of()));
        when(authService.rafraichir("mauvais")).thenThrow(new JetonInvalideException());
        mvc.perform(json(post("/api/v1/auth/refresh"), "{\"refreshToken\":\"bon\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").value("acc2"));
        mvc.perform(json(post("/api/v1/auth/refresh"), "{\"refreshToken\":\"mauvais\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.title").value("Jeton invalide"));
    }

    @Test
    void jwksEstPublic() throws Exception {
        when(jwtService.jwks()).thenReturn(Map.of("keys", List.of()));
        mvc.perform(get("/api/v1/auth/jwks")).andExpect(status().isOk()).andExpect(jsonPath("$.keys").isArray());
    }

    // ---------- routes protégées ----------

    @Test
    void meSansJetonDonne401EtAvecJetonRenvoieLUtilisateur() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        when(authService.moi(CIBLE)).thenReturn(dto(CIBLE));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer radio"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(CIBLE.toString()));
    }

    @Test
    void usersReserveALAdmin() throws Exception {
        mvc.perform(get("/api/v1/users").header("Authorization", "Bearer radio")).andExpect(status().isForbidden());
        when(utilisateurService.lister(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(dto(CIBLE))));
        mvc.perform(get("/api/v1/users").header("Authorization", "Bearer admin")).andExpect(status().isOk());
    }

    @Test
    void creerUtilisateurDonne201AvecLocation() throws Exception {
        when(utilisateurService.creer(any())).thenReturn(dto(CIBLE));
        mvc.perform(json(post("/api/v1/users").header("Authorization", "Bearer admin"),
                        "{\"email\":\"b@medvision.ma\",\"motDePasse\":\"motdepasse8\",\"nomAffiche\":\"B\",\"roles\":[\"RADIOLOGUE\"]}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/users/" + CIBLE)));
    }

    @Test
    void emailDejaUtiliseDonne409() throws Exception {
        when(utilisateurService.creer(any())).thenThrow(new EmailDejaUtiliseException("b@medvision.ma"));
        mvc.perform(json(post("/api/v1/users").header("Authorization", "Bearer admin"),
                        "{\"email\":\"b@medvision.ma\",\"motDePasse\":\"motdepasse8\",\"nomAffiche\":\"B\",\"roles\":[\"RADIOLOGUE\"]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.title").value("E-mail déjà utilisé"));
    }

    @Test
    void changerStatutEtRolesPassentLIdentiteDuDemandeur() throws Exception {
        when(utilisateurService.changerStatut(CIBLE, false, ADMIN_ID)).thenReturn(dto(CIBLE));
        mvc.perform(json(patch("/api/v1/users/" + CIBLE + "/statut").header("Authorization", "Bearer admin"), "{\"actif\":false}"))
                .andExpect(status().isOk());
        when(utilisateurService.changerRoles(eq(CIBLE), any(), eq(ADMIN_ID))).thenReturn(dto(CIBLE));
        mvc.perform(json(put("/api/v1/users/" + CIBLE + "/roles").header("Authorization", "Bearer admin"), "{\"roles\":[\"ADMIN\"]}"))
                .andExpect(status().isOk());
    }

    @Test
    void actionSurSoiDonne409EtUtilisateurIntrouvable404() throws Exception {
        when(utilisateurService.changerStatut(eq(ADMIN_ID), anyBoolean(), eq(ADMIN_ID)))
                .thenThrow(new ActionSurSoiInterditeException("Vous ne pouvez pas désactiver votre propre compte."));
        mvc.perform(json(patch("/api/v1/users/" + ADMIN_ID + "/statut").header("Authorization", "Bearer admin"), "{\"actif\":false}"))
                .andExpect(status().isConflict());
        when(utilisateurService.changerStatut(eq(CIBLE), anyBoolean(), eq(ADMIN_ID)))
                .thenThrow(new UtilisateurIntrouvableException(CIBLE));
        mvc.perform(json(patch("/api/v1/users/" + CIBLE + "/statut").header("Authorization", "Bearer admin"), "{\"actif\":true}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.title").value("Utilisateur introuvable"));
    }
}
