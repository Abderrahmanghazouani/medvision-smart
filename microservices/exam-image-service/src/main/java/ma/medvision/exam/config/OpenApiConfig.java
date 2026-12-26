package ma.medvision.exam.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Description du contrat OpenAPI publié sur /v3/api-docs.
 * En production, la Gateway pose X-User-Id et X-User-Roles après avoir vérifié le JWT.
 * Pour tester un service seul dans Swagger, on remplit ces deux en-têtes avec le bouton « Authorize ».
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI contratOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("exam-image-service")
                        .version("v1")
                        .description("Téléversement des examens (BUSI, Kvasir-SEG), lecture de l'image, suppression. Serveur gRPC GetImage sur le port 9090 (hors de cette page)."))
                .components(new Components()
                        .addSecuritySchemes("utilisateur", enTete("X-User-Id", "Identifiant de l'utilisateur (UUID), posé par la Gateway"))
                        .addSecuritySchemes("roles", enTete("X-User-Roles", "Rôles séparés par des virgules : RADIOLOGUE, ADMIN")))
                .addSecurityItem(new SecurityRequirement().addList("utilisateur").addList("roles"));
    }

    private static SecurityScheme enTete(String nom, String description) {
        return new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                .name(nom).description(description);
    }
}
