package ma.medvision.review.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * Avant chaque méthode annotée @RolesAutorises : lit l'utilisateur dans les en-têtes
 * et refuse (401 ou 403) s'il n'a aucun des rôles demandés.
 * Les exceptions levées ici passent par le GlobalExceptionHandler, comme les autres.
 */
@Component
public class ControleRolesInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest requete, HttpServletResponse reponse, Object handler) {
        if (!(handler instanceof HandlerMethod methode)) {
            return true;
        }
        RolesAutorises autorises = methode.getMethodAnnotation(RolesAutorises.class);
        if (autorises == null) {
            return true;
        }
        Utilisateur utilisateur = EntetesUtilisateur.lire(requete);
        boolean permis = Arrays.stream(autorises.value()).anyMatch(utilisateur::a);
        if (!permis) {
            throw new AccesRefuseException("Rôle insuffisant : il faut " + Arrays.toString(autorises.value())
                    + ", vous avez " + utilisateur.roles());
        }
        requete.setAttribute(EntetesUtilisateur.ATTRIBUT, utilisateur);
        return true;
    }
}
