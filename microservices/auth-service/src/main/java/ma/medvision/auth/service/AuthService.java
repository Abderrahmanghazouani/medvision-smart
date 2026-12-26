package ma.medvision.auth.service;

import ma.medvision.auth.config.SecurityProperties;
import ma.medvision.auth.dto.DemandeConnexion;
import ma.medvision.auth.dto.ReponseJetons;
import ma.medvision.auth.dto.UtilisateurDto;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.exception.CompteBloqueException;
import ma.medvision.auth.exception.IdentifiantsInvalidesException;
import ma.medvision.auth.exception.JetonInvalideException;
import ma.medvision.auth.exception.UtilisateurIntrouvableException;
import ma.medvision.auth.repository.UtilisateurRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Cas d'utilisation UC-04 « S'authentifier » et renouvellement des jetons. */
@Service
public class AuthService {

    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JetonRafraichissementService jetonsRafraichissement;
    private final SecurityProperties proprietes;
    // Hachage factice : même temps de réponse que l'e-mail existe ou non
    // (sinon un attaquant pourrait deviner quels e-mails ont un compte).
    private final String hachageFactice;

    public AuthService(UtilisateurRepository utilisateurs, PasswordEncoder passwordEncoder,
                       JwtService jwtService, JetonRafraichissementService jetonsRafraichissement,
                       SecurityProperties proprietes) {
        this.utilisateurs = utilisateurs;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jetonsRafraichissement = jetonsRafraichissement;
        this.proprietes = proprietes;
        this.hachageFactice = passwordEncoder.encode("mot-de-passe-factice");
    }

    /**
     * Connexion. noRollbackFor : le compteur d'échecs doit être enregistré
     * même si on répond par une erreur.
     */
    @Transactional(noRollbackFor = {IdentifiantsInvalidesException.class, CompteBloqueException.class})
    public ReponseJetons connecter(DemandeConnexion demande) {
        Instant maintenant = Instant.now();
        Utilisateur utilisateur = utilisateurs.findByEmailIgnoreCase(demande.email().trim()).orElse(null);

        if (utilisateur == null) {
            passwordEncoder.matches(demande.motDePasse(), hachageFactice);
            throw new IdentifiantsInvalidesException();
        }
        if (utilisateur.estBloque(maintenant)) {
            throw new CompteBloqueException(utilisateur.getBloqueJusqua());
        }
        boolean motDePasseCorrect = passwordEncoder.matches(demande.motDePasse(), utilisateur.getMotDePasseHash());
        if (!motDePasseCorrect || !utilisateur.isActif()) {
            utilisateur.enregistrerEchec(proprietes.maxEchecs(), proprietes.dureeBlocage(), maintenant);
            throw new IdentifiantsInvalidesException();      // même message : on ne dit pas ce qui est faux
        }

        utilisateur.enregistrerSucces(maintenant);
        return emettreJetons(utilisateur);
    }

    /** Échange un jeton de rafraîchissement contre une nouvelle paire de jetons. */
    @Transactional(noRollbackFor = JetonInvalideException.class)
    public ReponseJetons rafraichir(String refreshToken) {
        Utilisateur utilisateur = jetonsRafraichissement.consommer(refreshToken);
        if (!utilisateur.isActif()) {
            throw new JetonInvalideException();
        }
        return emettreJetons(utilisateur);
    }

    @Transactional(readOnly = true)
    public UtilisateurDto moi(UUID id) {
        return utilisateurs.findById(id).map(UtilisateurDto::depuis)
                .orElseThrow(() -> new UtilisateurIntrouvableException(id));
    }

    private ReponseJetons emettreJetons(Utilisateur utilisateur) {
        JwtService.JetonAcces acces = jwtService.emettre(utilisateur);
        String refresh = jetonsRafraichissement.creer(utilisateur);
        return new ReponseJetons(acces.valeur(), refresh, acces.expireDans(), acces.roles());
    }
}
