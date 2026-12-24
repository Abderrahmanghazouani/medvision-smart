package ma.medvision.review.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Format de pagination commun : content, page, size, totalElements. */
public record PageDTO<T>(List<T> content, int page, int size, long totalElements) {

    public static <E, T> PageDTO<T> de(Page<E> page, Function<E, T> conversion) {
        return new PageDTO<>(page.map(conversion).getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
