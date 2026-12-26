package ma.medvision.segmentation.api;

import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(java.util.NoSuchElementException.class) ResponseEntity<?> missing(Exception e){return ResponseEntity.status(404).body(Map.of("error","Ressource introuvable"));}
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class) ResponseEntity<?> invalid(Exception e){return ResponseEntity.badRequest().body(Map.of("error","Corps JSON invalide"));}
    @ExceptionHandler(Exception.class) ResponseEntity<?> failed(Exception e){log.error("Unhandled request failure type={}",e.getClass().getSimpleName(),e);return ResponseEntity.status(500).body(Map.of("error","Erreur interne"));}
}
