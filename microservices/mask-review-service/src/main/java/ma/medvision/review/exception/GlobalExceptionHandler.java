package ma.medvision.review.exception;

import jakarta.servlet.http.HttpServletRequest;
import ma.medvision.commons.security.AccesRefuseException;
import ma.medvision.commons.security.NonAuthentifieException;
import ma.medvision.review.storage.ObjetIntrouvableException;
import ma.medvision.review.storage.StockageIndisponibleException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.net.URI;
import java.util.UUID;

/** Toutes les erreurs deviennent des Problem Details (RFC 9457) + correlationId. */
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

    @ExceptionHandler({RevueIntrouvableException.class, ObjetIntrouvableException.class})
    ProblemDetail introuvable(RuntimeException e, HttpServletRequest r) {
        return probleme(HttpStatus.NOT_FOUND, "Ressource absente", e.getMessage(), r);
    }

    @ExceptionHandler(DecisionInvalideException.class)
    ProblemDetail invalide(DecisionInvalideException e, HttpServletRequest r) {
        return probleme(HttpStatus.BAD_REQUEST, "Décision invalide", e.getMessage(), r);
    }

    /**
     * @Version : la revue a été modifiée par quelqu'un d'autre entre-temps.
     * La contrainte UNIQUE (revue_id, version) sert de deuxième filet de sécurité.
     */
    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    ProblemDetail concurrence(Exception e, HttpServletRequest r) {
        return probleme(HttpStatus.CONFLICT, "Revue modifiée entre-temps",
                "Un autre radiologue a modifié cette revue : rechargez-la puis recommencez", r);
    }

    @ExceptionHandler(ConflitRevueException.class)
    ProblemDetail conflit(ConflitRevueException e, HttpServletRequest r) {
        return probleme(HttpStatus.CONFLICT, "Conflit", e.getMessage(), r);
    }

    @ExceptionHandler(FichierTropGrosException.class)
    ProblemDetail taille(FichierTropGrosException e, HttpServletRequest r) {
        return probleme(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux", e.getMessage(), r);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tailleConteneur(MaxUploadSizeExceededException e, HttpServletRequest r) {
        return probleme(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux", "Le masque dépasse 10 Mo", r);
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

    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail requeteInvalide(Exception e, HttpServletRequest r) {
        return probleme(HttpStatus.BAD_REQUEST, "Requête invalide", e.getMessage(), r);
    }
}
