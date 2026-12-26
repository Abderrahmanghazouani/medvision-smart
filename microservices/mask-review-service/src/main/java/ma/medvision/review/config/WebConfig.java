package ma.medvision.review.config;

import ma.medvision.review.security.ControleRolesInterceptor;
import ma.medvision.review.security.UtilisateurArgumentResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/** Branche le contrôle des rôles et le paramètre Utilisateur dans Spring MVC. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final ControleRolesInterceptor controleRoles;
    private final UtilisateurArgumentResolver utilisateurResolver;

    public WebConfig(ControleRolesInterceptor controleRoles, UtilisateurArgumentResolver utilisateurResolver) {
        this.controleRoles = controleRoles;
        this.utilisateurResolver = utilisateurResolver;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registre) {
        registre.addInterceptor(controleRoles).addPathPatterns("/api/**");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(utilisateurResolver);
    }
}
