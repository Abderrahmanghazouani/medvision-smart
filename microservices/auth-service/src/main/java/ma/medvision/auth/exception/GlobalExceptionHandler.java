package ma.medvision.auth.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Transforme les exceptions en réponses ProblemDetail (RFC 9457),
 * le format d'erreur commun à tous nos services (dossier de conception).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IdentifiantsInvalidesException.class)
    public ProblemDetail identifiants(IdentifiantsInvalidesException e) {
        return probleme(HttpStatus.UNAUTHORIZED, "Identifiants invalides", e.getMessage());
    }

    @ExceptionHandler(JetonInvalideException.class)
    public ProblemDetail jeton(JetonInvalideException e) {
        return probleme(HttpStatus.UNAUTHORIZED, "Jeton invalide", e.getMessage());
    }

    @ExceptionHandler(CompteBloqueException.class)
    public ProblemDetail bloque(CompteBloqueException e) {
        ProblemDetail p = probleme(HttpStatus.LOCKED, "Compte bloqué", e.getMessage());
        p.setProperty("bloqueJusqua", e.getJusqua());
        return p;
    }

    @ExceptionHandler(EmailDejaUtiliseException.class)
    public ProblemDetail email(EmailDejaUtiliseException e) {
        return probleme(HttpStatus.CONFLICT, "E-mail déjà utilisé", e.getMessage());
    }

    @ExceptionHandler(ActionSurSoiInterditeException.class)
    public ProblemDetail actionSurSoi(ActionSurSoiInterditeException e) {
        return probleme(HttpStatus.CONFLICT, "Action interdite sur votre propre compte", e.getMessage());
    }

    @ExceptionHandler(UtilisateurIntrouvableException.class)
    public ProblemDetail introuvable(UtilisateurIntrouvableException e) {
        return probleme(HttpStatus.NOT_FOUND, "Utilisateur introuvable", e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validation(MethodArgumentNotValidException e) {
        ProblemDetail p = probleme(HttpStatus.BAD_REQUEST, "Requête invalide", "Un ou plusieurs champs sont invalides.");
        Map<String, String> erreurs = e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(f -> f.getField(),
                        f -> f.getDefaultMessage() == null ? "invalide" : f.getDefaultMessage(),
                        (a, b) -> a));
        p.setProperty("erreurs", erreurs);
        return p;
    }

    private static ProblemDetail probleme(HttpStatus statut, String titre, String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(statut, detail);
        p.setTitle(titre);
        return p;
    }
}
