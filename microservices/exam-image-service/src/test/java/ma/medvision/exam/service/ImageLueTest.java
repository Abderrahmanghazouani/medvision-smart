package ma.medvision.exam.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** ImageLue contient un tableau d'octets : égalité et affichage portent sur son contenu. */
class ImageLueTest {

    @Test
    void egaliteSurLeContenuDuTableau() {
        var a = new ExamenService.ImageLue(null, "image/png", new byte[]{1, 2});
        var b = new ExamenService.ImageLue(null, "image/png", new byte[]{1, 2});
        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b)
                .isNotEqualTo(new ExamenService.ImageLue(null, "image/png", new byte[]{9}))
                .isNotEqualTo("autre");
        assertThat(a.toString()).contains("2 octets").doesNotContain("[B@");
        assertThat(new ExamenService.ImageLue(null, null, null).toString()).contains("0 octets");
    }
}
