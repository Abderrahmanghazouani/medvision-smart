package ma.medvision.auth.service;

import ma.medvision.auth.dto.CreationUtilisateurDto;
import ma.medvision.auth.dto.UtilisateurDto;
import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Role;
import ma.medvision.auth.entity.Utilisateur;
import ma.medvision.auth.exception.ActionSurSoiInterditeException;
import ma.medvision.auth.exception.EmailDejaUtiliseException;
import ma.medvision.auth.exception.UtilisateurIntrouvableException;
import ma.medvision.auth.repository.RoleRepository;
import ma.medvision.auth.repository.UtilisateurRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Gestion des comptes par l'administrateur (/api/v1/users). */
@Service
public class UtilisateurService {

    private final UtilisateurRepository utilisateurs;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final JetonRafraichissementService jetonsRafraichissement;

    public UtilisateurService(UtilisateurRepository utilisateurs, RoleRepository roles,
                              PasswordEncoder passwordEncoder, JetonRafraichissementService jetonsRafraichissement) {
        this.utilisateurs = utilisateurs;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.jetonsRafraichissement = jetonsRafraichissement;
    }

    @Transactional(readOnly = true)
    public Page<UtilisateurDto> lister(Pageable pageable) {
        return utilisateurs.findAll(pageable).map(UtilisateurDto::depuis);
    }

    @Transactional
    public UtilisateurDto creer(CreationUtilisateurDto dto) {
        if (utilisateurs.existsByEmailIgnoreCase(dto.email().trim())) {
            throw new EmailDejaUtiliseException(dto.email());
        }
        Utilisateur utilisateur = new Utilisateur(dto.email(), passwordEncoder.encode(dto.motDePasse()),
                dto.nomAffiche(), chargerRoles(dto.roles()));
        return UtilisateurDto.depuis(utilisateurs.save(utilisateur));
    }

    @Transactional
    public UtilisateurDto changerStatut(UUID id, boolean actif, UUID demandeur) {
        if (!actif && id.equals(demandeur)) {
            throw new ActionSurSoiInterditeException("Vous ne pouvez pas désactiver votre propre compte.");
        }
        Utilisateur utilisateur = trouver(id);
        utilisateur.setActif(actif);
        if (!actif) {
            jetonsRafraichissement.revoquerTous(utilisateur);   // un compte désactivé ne peut plus se renouveler
        }
        return UtilisateurDto.depuis(utilisateur);
    }

    @Transactional
    public UtilisateurDto changerRoles(UUID id, Set<NomRole> nouveauxRoles, UUID demandeur) {
        if (id.equals(demandeur) && !nouveauxRoles.contains(NomRole.ADMIN)) {
            throw new ActionSurSoiInterditeException("Vous ne pouvez pas retirer votre propre rôle ADMIN.");
        }
        Utilisateur utilisateur = trouver(id);
        utilisateur.setRoles(chargerRoles(nouveauxRoles));
        return UtilisateurDto.depuis(utilisateur);
    }

    private Utilisateur trouver(UUID id) {
        return utilisateurs.findById(id).orElseThrow(() -> new UtilisateurIntrouvableException(id));
    }

    private Set<Role> chargerRoles(Set<NomRole> noms) {
        return new HashSet<>(roles.findByNomIn(noms));
    }
}
