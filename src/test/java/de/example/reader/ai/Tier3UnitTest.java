package de.example.reader.ai;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Reine Hilfsfunktionen aus Stufe 3 der KI-Erweiterungen. */
class Tier3UnitTest {

    @Test
    void guessesLanguageOnlyWhenTheTextIsClear() {
        assertThat(LanguageGuess.detect("The government said on Monday that the new rules will be in place "
                + "for all of the people who are living in the city and that they have to follow them."))
                .isEqualTo("en");
        assertThat(LanguageGuess.detect("Die Regierung hat am Montag gesagt, dass die neuen Regeln für alle "
                + "Menschen gelten, die in der Stadt leben, und dass sie sich an sie halten müssen."))
                .isEqualTo("de");
        assertThat(LanguageGuess.detect("Le gouvernement a annoncé lundi que les nouvelles règles seront en "
                + "place pour tous les habitants de la ville et qu'ils doivent les suivre dans la vie."))
                .isEqualTo("fr");
        assertThat(LanguageGuess.detect("Kernel 7.0 released")).isNull();
        // Zerlegte Umlaute (NFD, z. B. vom Mac) zählen wie zusammengesetzte
        String german = "für über für über für über für über Grüße Bäume Häuser Züge Töne Räume Flüsse";
        assertThat(LanguageGuess.detect(german)).isEqualTo("de");
        assertThat(LanguageGuess.detect(Normalizer.normalize(german, Normalizer.Form.NFD))).isEqualTo("de");
        assertThat(LanguageGuess.detect(null)).isNull();
        assertThat(LanguageGuess.code("Deutsch")).isEqualTo("de");
        assertThat(LanguageGuess.code("english")).isEqualTo("en");
        assertThat(LanguageGuess.code("Klingonisch")).isNull();
        assertThat(LanguageGuess.name("en")).isEqualTo("Englisch");
    }

    @Test
    void paragraphsKeepBlocksAndListItems() {
        assertThat(AiText.paragraphs("<h2>Titel</h2><p>Erster <b>Absatz</b>.</p><ul><li>Eins</li><li>Zwei</li></ul>"
                + "<p>Ende<br>neue Zeile</p>"))
                .isEqualTo("Titel\n\nErster Absatz.\n\n- Eins\n- Zwei\n\nEnde\nneue Zeile");
        assertThat(AiText.paragraphs(null)).isEmpty();
    }

    @Test
    void filterAnswersAreValidated() {
        AiConditionService service = new AiConditionService(null, null, null, JsonMapper.builder().build());
        assertThat(service.parse("{\"matches\": [1, 3]}", 3)).containsExactly(true, false, true);
        assertThat(service.parse("```json\n{\"matches\": [\"2\"]}\n```", 2)).containsExactly(false, true);
        assertThat(service.parse("{\"matches\": []}", 2)).containsExactly(false, false);
        assertThat(service.parse("{\"matches\": [4]}", 3)).isNull();
        assertThat(service.parse("{\"treffer\": [1]}", 3)).isNull();
        assertThat(service.parse("Artikel 1 passt.", 3)).isNull();
    }

    @Test
    void rankingLearnsDirectionAndFeedPreference() {
        Random random = new Random(7);
        List<RankingService.Sample> samples = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            boolean positive = i % 3 != 0;
            float[] v = new float[8];
            v[positive ? 0 : 1] = 1f;
            for (int j = 2; j < v.length; j++) {
                v[j] = (float) (random.nextGaussian() * 0.3);
            }
            samples.add(new RankingService.Sample(AiText.normalize(v), positive ? 1L : 2L, positive));
        }
        RankingService.Model model = RankingService.fit(samples, "m|8", Instant.EPOCH);
        float[] liked = AiText.normalize(new float[]{1, 0, 0, 0, 0, 0, 0, 0});
        float[] disliked = AiText.normalize(new float[]{0, 1, 0, 0, 0, 0, 0, 0});
        assertThat(model.score(liked, 1L)).isGreaterThan(0.8);
        assertThat(model.score(disliked, 2L)).isLessThan(0.2);
        assertThat(model.score(liked, 3L)).isGreaterThan(model.score(disliked, 3L));
        assertThat(model.feedBias().get(1L)).isGreaterThan(model.feedBias().get(2L));
    }
}
