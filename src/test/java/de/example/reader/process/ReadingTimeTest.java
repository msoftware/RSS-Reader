package de.example.reader.process;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReadingTimeTest {

    @Test
    void roundsUpAndHasAMinimumOfOneMinute() {
        assertThat(ReadingTime.ofText(null)).isNull();
        assertThat(ReadingTime.ofText("  ")).isNull();
        assertThat(ReadingTime.ofText("eins")).isEqualTo(1);
        assertThat(ReadingTime.ofText("wort ".repeat(200))).isEqualTo(1);
        assertThat(ReadingTime.ofText("wort ".repeat(201))).isEqualTo(2);
        assertThat(ReadingTime.ofHtml("<p>" + "wort ".repeat(799) + "</p><p>ende</p>")).isEqualTo(4);
        assertThat(ReadingTime.ofHtml("<img src=x>")).isNull();
    }
}
