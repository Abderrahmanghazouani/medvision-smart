package ma.medvision.auth.controller;

import jakarta.validation.Valid;
import ma.medvision.auth.dto.ChangementRolesDto;
import ma.medvision.auth.dto.ChangementStatutDto;
import ma.medvision.auth.dto.CreationUtilisateurDto;
import ma.medvision.auth.dto.UtilisateurDto;
import ma.medvision.auth.service.UtilisateurService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

/** Gestion des comptes : réservée au rôle ADMIN (voir SecurityConfig). */
@RestController
@RequestMapping("/api/v1/users")
public class UtilisateurController {

    private final UtilisateurService service;

    public UtilisateurController(UtilisateurService service) {
        this.service = service;
    }

    @GetMapping
    public Page<UtilisateurDto> lister(Pageable pageable) {
        return service.lister(pageable);
    }

    @PostMapping
    public ResponseEntity<UtilisateurDto> creer(@Valid @RequestBody CreationUtilisateurDto dto) {
        UtilisateurDto cree = service.creer(dto);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(cree.id()).toUri();
        return ResponseEntity.created(location).body(cree);      // 201 + en-tête Location
    }

    @PatchMapping("/{id}/statut")
    public UtilisateurDto changerStatut(@PathVariable UUID id, @Valid @RequestBody ChangementStatutDto dto) {
        return service.changerStatut(id, dto.actif());
    }

    @PutMapping("/{id}/roles")
    public UtilisateurDto changerRoles(@PathVariable UUID id, @Valid @RequestBody ChangementRolesDto dto) {
        return service.changerRoles(id, dto.roles());
    }
}
