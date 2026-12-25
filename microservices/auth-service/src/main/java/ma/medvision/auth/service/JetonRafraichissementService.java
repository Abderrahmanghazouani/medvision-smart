package ma.medvision.auth.service;

import ma.medvision.auth.config.SecurityProperties;
import ma.medvision.auth.entity.JetonRafraichissement;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.exception.JetonInvalideException;
import ma.medvision.auth.repository.JetonRafraichissementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Jetons de rafraîchissement : aléatoires, stockés hachés, à usage unique (rotation).
 * Si un jeton déjà utilisé est présenté, c'est le signe d'un vol : on révoque
 * tous les jetons de l'utilisateur.
 */
@Service
public class JetonRafraichissementService {

    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private final JetonRafraichissementRepository jetons;
    private final SecurityProperties proprietes;

    public JetonRafraichissementService(JetonRafraichissementRepository jetons, SecurityProperties proprietes) {
        this.jetons = jetons;
        this.proprietes = proprietes;
    }

    /** Crée un jeton et renvoie sa valeur en clair (la seule fois où elle existe). */
    @Transactional
    public String creer(Utilisateur utilisateur) {
        byte[] octets = new byte[32];                       // 256 bits d'aléa
        ALEATOIRE.nextBytes(octets);
        String valeur = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        jetons.save(new JetonRafraichissement(utilisateur, hacher(valeur),
                Instant.now().plus(proprietes.refreshTokenValidity())));
        return valeur;
    }

    /** Vérifie et « consomme » un jeton ; renvoie son propriétaire. */
    @Transactional(noRollbackFor = JetonInvalideException.class)
    public Utilisateur consommer(String valeur) {
        JetonRafraichissement jeton = jetons.findByValeurHash(hacher(valeur))
                .orElseThrow(JetonInvalideException::new);
        if (jeton.isRevoque()) {
            // Réutilisation d'un jeton déjà consommé : vol probable.
            jetons.revoquerTous(jeton.getUtilisateur().getId());
            throw new JetonInvalideException();
        }
        if (jeton.estExpire(Instant.now())) {
            throw new JetonInvalideException();
        }
        jeton.revoquer();                                   // usage unique
        return jeton.getUtilisateur();
    }

    @Transactional
    public void revoquerTous(Utilisateur utilisateur) {
        jetons.revoquerTous(utilisateur.getId());
    }

    /**
     * SHA-256 suffit ici (et non BCrypt) : le jeton est déjà long et aléatoire,
     * et il faut pouvoir le retrouver par son empreinte.
     */
    static String hacher(String valeur) {
        try {
            byte[] empreinte = MessageDigest.getInstance("SHA-256")
                    .digest(valeur.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(empreinte);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
