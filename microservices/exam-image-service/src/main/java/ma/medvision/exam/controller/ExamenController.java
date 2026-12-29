package ma.medvision.exam.controller;

import jakarta.validation.Valid;
import ma.medvision.exam.dto.ExamenCreationDTO;
import ma.medvision.exam.dto.ExamenDTO;
import ma.medvision.exam.dto.ExamenResumeDTO;
import ma.medvision.exam.dto.PageDTO;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.StatutExamen;
import ma.medvision.exam.mapper.ExamenMapper;
import ma.medvision.commons.security.Role;
import ma.medvision.commons.security.RolesAutorises;
import ma.medvision.commons.security.Utilisateur;
import ma.medvision.exam.service.ExamenService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;

/**
 * API REST d'exam-image-service (dossier de conception, tableau « API d'exam-image-service »).
 * Aucune logique métier ici : on reçoit, on appelle le service, on convertit en DTO.
 */
@RestController
@RequestMapping("/api/v1/exams")
public class ExamenController {

    /*
     * Droits (dossier d'architecture, tableau « Droits par rôle ») :
     * - envoyer un examen : RADIOLOGUE ;
     * - consulter : RADIOLOGUE et ADMIN (l'administrateur est en lecture seule) ;
     * - supprimer : le RADIOLOGUE qui a créé l'examen (BF-06), ou un ADMIN (demande de l'équipe, 26 déc.).
     * L'utilisateur et ses rôles viennent des en-têtes X-User-Id et X-User-Roles posés par la Gateway.
     */

    private final ExamenService service;

    public ExamenController(ExamenService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RolesAutorises(Role.RADIOLOGUE)
    public ResponseEntity<ExamenDTO> creer(@RequestPart("image") MultipartFile image,
                                           @RequestPart("metadonnees") @Valid ExamenCreationDTO metadonnees,
                                           Utilisateur utilisateur)
            throws IOException {
        Examen examen = service.creer(metadonnees, image.getBytes(), image.getOriginalFilename(), utilisateur.id());
        return ResponseEntity.created(URI.create("/api/v1/exams/" + examen.getId()))   // en-tête Location
                .body(ExamenMapper.versDto(examen));
    }

    @GetMapping
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public PageDTO<ExamenResumeDTO> lister(@RequestParam(required = false) JeuDonnees jeuDonnees,
                                           @RequestParam(required = false) StatutExamen statut,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
                                           @PageableDefault(size = 20, sort = "dateCreation", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageDTO.de(service.lister(jeuDonnees, statut, du, au, pageable), ExamenMapper::versResume);
    }

    @GetMapping("/{id}")
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public ExamenDTO lire(@PathVariable UUID id) {
        return ExamenMapper.versDto(service.lire(id));
    }

    @GetMapping("/{id}/image")
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public ResponseEntity<byte[]> image(@PathVariable UUID id) {
        ExamenService.ImageLue image = service.lireImage(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.typeMime())).body(image.contenu());
    }

    @DeleteMapping("/{id}")
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public ResponseEntity<Void> supprimer(@PathVariable UUID id, Utilisateur utilisateur) {
        service.supprimer(id, utilisateur);   // 403 pour un radiologue qui n'a pas créé l'examen
        return ResponseEntity.noContent().build();
    }
}
