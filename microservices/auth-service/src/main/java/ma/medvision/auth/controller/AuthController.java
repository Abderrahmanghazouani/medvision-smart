package ma.medvision.auth.controller;

import jakarta.validation.Valid;
import ma.medvision.auth.dto.DemandeConnexion;
import ma.medvision.auth.dto.DemandeRafraichissement;
import ma.medvision.auth.dto.ReponseJetons;
import ma.medvision.auth.dto.UtilisateurDto;
import ma.medvision.auth.service.AuthService;
import ma.medvision.auth.service.JwtService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** Routes d'authentification : le contrôleur ne fait que recevoir et déléguer. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, JwtService jwtService) {
        this.authService = authService;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ReponseJetons login(@Valid @RequestBody DemandeConnexion demande) {
        return authService.connecter(demande);
    }

    @PostMapping("/refresh")
    public ReponseJetons refresh(@Valid @RequestBody DemandeRafraichissement demande) {
        return authService.rafraichir(demande.refreshToken());
    }

    /** L'utilisateur connecté, identifié par le "sub" de son JWT. */
    @GetMapping("/me")
    public UtilisateurDto moi(@AuthenticationPrincipal Jwt jwt) {
        return authService.moi(UUID.fromString(jwt.getSubject()));
    }

    /** Clé publique, utilisée par la Gateway pour vérifier les jetons. */
    @GetMapping("/jwks")
    public Map<String, Object> jwks() {
        return jwtService.jwks();
    }
}
