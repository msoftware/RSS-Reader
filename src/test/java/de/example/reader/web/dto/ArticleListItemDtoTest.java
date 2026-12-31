package de.example.reader.web.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ArticleListItemDtoTest {

    @Test
    void teaserDropsBulletsAndBoldMarks() {
        assertThat(ArticleListItemDto.teaser("- Punkt eins\n* **Punkt** zwei\n•Punkt drei"))
                .isEqualTo("Punkt eins · Punkt zwei · Punkt drei");
        // Fettschrift am Zeilenanfang ist kein Spiegelstrich, ein Minuszeichen auch nicht
        assertThat(ArticleListItemDto.teaser("**Kernel**: neu\n-5 Grad")).isEqualTo("Kernel: neu · -5 Grad");
    }
}
