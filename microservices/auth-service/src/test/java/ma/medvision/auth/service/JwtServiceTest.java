package ma.medvision.auth.service;

import com.nimbusds.jose.jwk.RSAKey;
import ma.medvision.auth.config.JwtKeysConfig;
import ma.medvision.auth.config.SecurityProperties;
import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import ma.medvision.auth.entity.Utilisateur;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Vérifie qu'un jeton émis est bien signé, lisible et porte les bonnes informations. */
class JwtServiceTest {

    @Test
    void leJetonEstSigneEtContientLIdentifiantLesRolesEtUneDureeDe15Minutes() throws Exception {
        JwtKeysConfig config = new JwtKeysConfig();
        RSAKey cle = config.rsaKey();
        JwtDecoder decoder = config.jwtDecoder(cle);
        SecurityProperties proprietes = new SecurityProperties(
                "medvision-auth", Duration.ofMinutes(15), Duration.ofDays(7), 5, Duration.ofMinutes(15));
        JwtService service = new JwtService(config.jwtEncoder(cle), cle, proprietes);

        Utilisateur admin = new Utilisateur("admin@medvision.ma", "hash", "Admin",
                Set.of(new Role(NomRole.ADMIN), new Role(NomRole.RADIOLOGUE)));

        JwtService.JetonAcces jeton = service.emettre(admin);
        Jwt lu = decoder.decode(jeton.valeur());                 // échoue si la signature est fausse

        assertThat(lu.getSubject()).isEqualTo(admin.getId().toString());
        assertThat(lu.getClaimAsStringList("roles")).containsExactly("ADMIN", "RADIOLOGUE");
        assertThat(lu.getClaimAsString("iss")).isEqualTo("medvision-auth");
        assertThat(Duration.between(lu.getIssuedAt(), lu.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(lu.getHeaders()).containsEntry("kid", cle.getKeyID());
        assertThat(jeton.expireDans()).isEqualTo(900);
    }

    @Test
    void leJwksNeContientQueLaClePublique() throws Exception {
        JwtKeysConfig config = new JwtKeysConfig();
        RSAKey cle = config.rsaKey();
        JwtService service = new JwtService(config.jwtEncoder(cle), cle, null);

        Map<String, Object> jwks = service.jwks();

        @SuppressWarnings("unchecked")
        Map<String, Object> clePubliee = ((java.util.List<Map<String, Object>>) jwks.get("keys")).get(0);
        assertThat(clePubliee).containsEntry("kid", cle.getKeyID()).containsEntry("kty", "RSA");
        assertThat(clePubliee).doesNotContainKey("d");          // "d" = exposant privé RSA
    }
}
