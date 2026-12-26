package ma.medvision.review.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Permet d'écrire « Utilisateur utilisateur » en paramètre d'une méthode de contrôleur. */
@Component
public class UtilisateurArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parametre) {
        return Utilisateur.class.equals(parametre.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parametre, ModelAndViewContainer mav,
                                  NativeWebRequest requeteWeb, WebDataBinderFactory binder) {
        HttpServletRequest requete = requeteWeb.getNativeRequest(HttpServletRequest.class);
        Object deja = requete.getAttribute(EntetesUtilisateur.ATTRIBUT);
        return deja != null ? deja : EntetesUtilisateur.lire(requete);
    }
}
