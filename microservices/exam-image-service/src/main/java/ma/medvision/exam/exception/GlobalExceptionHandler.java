package ma.medvision.exam.exception;

import jakarta.servlet.http.HttpServletRequest;
import ma.medvision.commons.security.AccesRefuseException;
import ma.medvision.commons.security.NonAuthentifieException;
import ma.medvision.exam.storage.ObjetIntrouvableException;
import ma.medvision.exam.storage.StockageIndisponibleException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.net.URI;
import java.util.UUID;

/**
 * Transforme TOUTES les erreurs en réponse « Problem Details » (RFC 9457) :
 * type, title, status, detail, instance + correlationId (règle commune du dossier de conception).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    public static final String EN_TETE_CORRELATION = "X-Correlation-Id";

    private ProblemDetail probleme(HttpStatus statut, String titre, String detail, HttpServletRequest requete) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(statut, detail);
        pd.setTitle(titre);
        pd.setType(URI.create("urn:medvision:probleme:" + statut.value()));
        pd.setInstance(URI.create(requete.getRequestURI()));
        String correlation = requete.getHeader(EN_TETE_CORRELATION);
        pd.setProperty("correlationId", correlation != null ? correlation : UUID.randomUUID().toString());
        return pd;
    }

    @ExceptionHandler(FormatNonPrisEnChargeException.class)
    ProblemDetail format(FormatNonPrisEnChargeException e, HttpServletRequest r) {
        return probleme(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Format non pris en charge", e.getMessage(), r);
    }

    @ExceptionHandler(FichierTropGrosException.class)
    ProblemDetail taille(FichierTropGrosException e, HttpServletRequest r) {
        return probleme(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux", e.getMessage(), r);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tailleConteneur(MaxUploadSizeExceededException e, HttpServletRequest r) {
        return probleme(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux", "Le fichier dépasse 10 Mo", r);
    }

    @ExceptionHandler(MetadonneeIdentifianteException.class)
    ProblemDetail identifiante(MetadonneeIdentifianteException e, HttpServletRequest r) {
        ProblemDetail pd = probleme(HttpStatus.UNPROCESSABLE_ENTITY, "Métadonnée identifiante refusée", e.getMessage(), r);
        pd.setProperty("champ", e.getChamp());
        return pd;
    }

    @ExceptionHandler({ExamenIntrouvableException.class, ObjetIntrouvableException.class})
    ProblemDetail introuvable(RuntimeException e, HttpServletRequest r) {
        return probleme(HttpStatus.NOT_FOUND, "Ressource absente", e.getMessage(), r);
    }

    @ExceptionHandler(NonAuthentifieException.class)
    ProblemDetail nonAuthentifie(NonAuthentifieException e, HttpServletRequest r) {
        return probleme(HttpStatus.UNAUTHORIZED, "Non authentifié", e.getMessage(), r);
    }

    @ExceptionHandler(AccesRefuseException.class)
    ProblemDetail accesRefuse(AccesRefuseException e, HttpServletRequest r) {
        return probleme(HttpStatus.FORBIDDEN, "Rôle insuffisant", e.getMessage(), r);
    }

    @ExceptionHandler(StockageIndisponibleException.class)
    ProblemDetail stockage(StockageIndisponibleException e, HttpServletRequest r) {
        return probleme(HttpStatus.SERVICE_UNAVAILABLE, "Stockage indisponible", e.getMessage(), r);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e, HttpServletRequest r) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " : " + f.getDefaultMessage())
                .reduce((a, b) -> a + " ; " + b).orElse("Requête invalide");
        return probleme(HttpStatus.BAD_REQUEST, "Requête invalide", detail, r);
    }

    @ExceptionHandler({MissingServletRequestPartException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class, MissingRequestHeaderException.class})
    ProblemDetail requeteInvalide(Exception e, HttpServletRequest r) {
        return probleme(HttpStatus.BAD_REQUEST, "Requête invalide", e.getMessage(), r);
    }
}
