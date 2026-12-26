package ma.medvision.auth.config;

import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.repository.RoleRepository;
import ma.medvision.auth.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;

/**
 * Crée le premier administrateur au démarrage, s'il n'en existe aucun,
 * à partir des variables d'environnement ADMIN_EMAIL et ADMIN_PASSWORD.
 * Aucun identifiant n'est écrit dans le code.
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UtilisateurRepository utilisateurs;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String motDePasse;

    public AdminInitializer(UtilisateurRepository utilisateurs, RoleRepository roles,
                            PasswordEncoder passwordEncoder,
                            @Value("${medvision.admin.email:}") String email,
                            @Value("${medvision.admin.mot-de-passe:}") String motDePasse) {
        this.utilisateurs = utilisateurs;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.motDePasse = motDePasse;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (utilisateurs.existsByRoles_Nom(NomRole.ADMIN)) {
            return;
        }
        if (email.isBlank() || motDePasse.isBlank()) {
            log.warn("Aucun administrateur : définissez ADMIN_EMAIL et ADMIN_PASSWORD pour en créer un.");
            return;
        }
        var admin = new Utilisateur(email, passwordEncoder.encode(motDePasse), "Administrateur",
                new HashSet<>(roles.findByNomIn(java.util.List.of(NomRole.ADMIN))));
        utilisateurs.save(admin);
        log.info("Administrateur initial créé : {}", admin.getEmail());
    }
}
