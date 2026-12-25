package ma.medvision.auth.service;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import ma.medvision.auth.config.SecurityProperties;
import ma.medvision.auth.entity.Utilisateur;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Fabrique les JWT d'accès et publie la clé publique (JWKS). */
@Service
public class JwtService {

    /** Le jeton d'accès émis, avec ce qu'il faut renvoyer au client. */
    public record JetonAcces(String valeur, long expireDans, List<String> roles) {
    }

    private final JwtEncoder encoder;
    private final RSAKey rsaKey;
    private final SecurityProperties proprietes;

    public JwtService(JwtEncoder encoder, RSAKey rsaKey, SecurityProperties proprietes) {
        this.encoder = encoder;
        this.rsaKey = rsaKey;
        this.proprietes = proprietes;
    }

    public JetonAcces emettre(Utilisateur utilisateur) {
        Instant maintenant = Instant.now();
        List<String> roles = utilisateur.getRoles().stream()
                .map(r -> r.getNom().name()).sorted().toList();

        // Le contenu du jeton (les "claims") : qui, quand, jusqu'à quand, avec quels rôles.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(proprietes.issuer())                         // iss
                .subject(utilisateur.getId().toString())             // sub = identifiant de l'utilisateur
                .issuedAt(maintenant)                                // iat
                .expiresAt(maintenant.plus(proprietes.accessTokenValidity()))  // exp
                .claim("email", utilisateur.getEmail())
                .claim("roles", roles)
                .build();

        // L'en-tête : algorithme RS256 et identifiant de la clé (kid).
        JwsHeader entete = JwsHeader.with(SignatureAlgorithm.RS256).keyId(rsaKey.getKeyID()).build();

        String valeur = encoder.encode(JwtEncoderParameters.from(entete, claims)).getTokenValue();
        return new JetonAcces(valeur, proprietes.accessTokenValidity().toSeconds(), roles);
    }

    /** JWK Set public : uniquement la clé publique, jamais la privée. */
    public Map<String, Object> jwks() {
        return new JWKSet(rsaKey.toPublicJWK()).toJSONObject();
    }
}
