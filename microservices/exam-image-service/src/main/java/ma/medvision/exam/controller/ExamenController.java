package ma.medvision.exam.controller;

import jakarta.validation.Valid;
import ma.medvision.exam.dto.ExamenCreationDTO;
import ma.medvision.exam.dto.ExamenDTO;
import ma.medvision.exam.dto.ExamenResumeDTO;
import ma.medvision.exam.dto.PageDTO;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.StatutExamen;
import ma.medvision.exam.exception.NonAuthentifieException;
import ma.medvision.exam.mapper.ExamenMapper;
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

    /**
     * Identité de l'utilisateur. Le jeton JWT est vérifié par la Gateway, qui transmet l'id dans cet en-tête.
     * (À confirmer avec Abderrahman quand api-gateway et auth-service seront prêts.)
     */
    public static final String EN_TETE_UTILISATEUR = "X-User-Id";

    private final ExamenService service;

    public ExamenController(ExamenService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ExamenDTO> creer(@RequestPart("image") MultipartFile image,
                                           @RequestPart("metadonnees") @Valid ExamenCreationDTO metadonnees,
                                           @RequestHeader(value = EN_TETE_UTILISATEUR, required = false) String utilisateur)
            throws IOException {
        Examen examen = service.creer(metadonnees, image.getBytes(), image.getOriginalFilename(), utilisateur(utilisateur));
        return ResponseEntity.created(URI.create("/api/v1/exams/" + examen.getId()))   // en-tête Location
                .body(ExamenMapper.versDto(examen));
    }

    @GetMapping
    public PageDTO<ExamenResumeDTO> lister(@RequestParam(required = false) JeuDonnees jeuDonnees,
                                           @RequestParam(required = false) StatutExamen statut,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
                                           @PageableDefault(size = 20, sort = "dateCreation", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageDTO.de(service.lister(jeuDonnees, statut, du, au, pageable), ExamenMapper::versResume);
    }

    @GetMapping("/{id}")
    public ExamenDTO lire(@PathVariable UUID id) {
        return ExamenMapper.versDto(service.lire(id));
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID id) {
        ExamenService.ImageLue image = service.lireImage(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.typeMime())).body(image.contenu());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable UUID id) {
        // 403 (rôle insuffisant) viendra avec la sécurité, quand les rôles seront transmis par la Gateway
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    private static UUID utilisateur(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            throw new NonAuthentifieException("En-tête " + EN_TETE_UTILISATEUR + " absent : utilisateur inconnu");
        }
        try {
            return UUID.fromString(valeur);
        } catch (IllegalArgumentException e) {
            throw new NonAuthentifieException("En-tête " + EN_TETE_UTILISATEUR + " invalide");
        }
    }
}
