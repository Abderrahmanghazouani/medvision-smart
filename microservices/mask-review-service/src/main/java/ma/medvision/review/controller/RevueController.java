package ma.medvision.review.controller;

import ma.medvision.review.dto.DecisionDTO;
import ma.medvision.review.dto.PageDTO;
import ma.medvision.review.dto.RevueDTO;
import ma.medvision.review.entity.Decision;
import ma.medvision.review.entity.StatutRevue;
import ma.medvision.review.entity.TypeDecision;
import ma.medvision.review.exception.DecisionInvalideException;
import ma.medvision.review.exception.GlobalExceptionHandler;
import ma.medvision.review.mapper.RevueMapper;
import ma.medvision.commons.security.Role;
import ma.medvision.commons.security.RolesAutorises;
import ma.medvision.commons.security.Utilisateur;
import ma.medvision.review.service.DecisionService;
import ma.medvision.review.service.RevueService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.UUID;

/** API REST de mask-review-service (dossier de conception, tableau « API de mask-review-service »). */
@RestController
@RequestMapping("/api/v1/reviews")
public class RevueController {

    /*
     * Droits (dossier d'architecture, tableau « Droits par rôle ») :
     * - valider, corriger ou rejeter un masque : RADIOLOGUE ;
     * - consulter les revues et l'historique : RADIOLOGUE et ADMIN.
     * L'utilisateur et ses rôles viennent des en-têtes X-User-Id et X-User-Roles posés par la Gateway.
     */

    private final RevueService revues;
    private final DecisionService decisions;

    public RevueController(RevueService revues, DecisionService decisions) {
        this.revues = revues;
        this.decisions = decisions;
    }

    @GetMapping
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public PageDTO<RevueDTO> lister(@RequestParam(required = false) StatutRevue statut,
                                    @RequestParam(required = false) UUID examId,
                                    @PageableDefault(size = 20, sort = "dateCreation", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageDTO.de(revues.lister(statut, examId, pageable), RevueMapper::versDto);
    }

    @GetMapping("/{id}")
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public RevueDTO lire(@PathVariable UUID id) {
        return RevueMapper.versDto(revues.lire(id));
    }

    @PostMapping(value = "/{id}/decision", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RolesAutorises(Role.RADIOLOGUE)
    public ResponseEntity<DecisionDTO> decider(@PathVariable UUID id,
                                               @RequestParam TypeDecision type,
                                               @RequestParam(required = false) String commentaire,
                                               @RequestPart(value = "masqueCorrige", required = false) MultipartFile masqueCorrige,
                                               @RequestParam(required = false) Integer verrou,
                                               Utilisateur utilisateur,
                                               @RequestHeader(value = GlobalExceptionHandler.EN_TETE_CORRELATION, required = false) String correlation)
            throws IOException {
        if (commentaire != null && commentaire.length() > 1000) {
            throw new DecisionInvalideException("Le commentaire dépasse 1000 caractères");
        }
        byte[] masque = masqueCorrige == null ? null : masqueCorrige.getBytes();
        Decision decision = decisions.decider(id, type, commentaire, masque, verrou, utilisateur.id(), correlation);
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create("/api/v1/reviews/" + id + "/historique"))
                .body(RevueMapper.versDto(decision));
    }

    @GetMapping("/{id}/historique")
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public List<DecisionDTO> historique(@PathVariable UUID id) {
        return revues.historique(id).stream().map(RevueMapper::versDto).toList();
    }

    @GetMapping("/{id}/masque-valide")
    @RolesAutorises({Role.RADIOLOGUE, Role.ADMIN})
    public ResponseEntity<byte[]> masqueValide(@PathVariable UUID id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(revues.masqueValide(id));
    }
}
