package ma.medvision.exam.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Format de pagination commun du dossier de conception : content, page, size, totalElements. */
public record PageDTO<T>(List<T> content, int page, int size, long totalElements) {

    public static <E, T> PageDTO<T> de(Page<E> page, Function<E, T> conversion) {
        return new PageDTO<>(page.map(conversion).getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
