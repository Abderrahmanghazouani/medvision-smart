package ma.medvision.exam.config;

import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.commons.security.ControleRolesInterceptor;
import ma.medvision.commons.security.UtilisateurArgumentResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/** Branche le contrôle des rôles et le paramètre Utilisateur dans Spring MVC. */
@Configuration
@Import({ControleRolesInterceptor.class, UtilisateurArgumentResolver.class})   // beans du module medvision-commons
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

    /** ?jeuDonnees=KVASIR_SEG dans une URL donne aussi KVASIR (même règle que pour le JSON). */
    @Override
    public void addFormatters(FormatterRegistry registre) {
        registre.addConverter(String.class, JeuDonnees.class, JeuDonnees::depuis);
    }
}
