package de.example.reader.video;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VttTextTest {

    @Test
    void removesTimingTagsAndRollingRepeatsOfAutomaticCaptions() {
        String vtt = """
                WEBVTT
                Kind: captions
                Language: en

                00:00:00.000 --> 00:00:02.000 align:start position:0%
                \s
                hello<00:00:00.500><c> world</c>

                00:00:02.000 --> 00:00:02.010 align:start position:0%
                hello world
                \s

                00:00:02.010 --> 00:00:04.000 align:start position:0%
                hello world
                this<00:00:02.500><c> is</c><00:00:03.000><c> &amp;</c><c> more</c>

                00:00:04.000 --> 00:00:06.000 align:start position:0%
                this is & more
                and 42 things
                """;
        assertThat(VttText.toPlain(vtt)).isEqualTo("hello world this is & more and 42 things");
    }

    @Test
    void skipsCueIdsAndNotesButKeepsNumbersInText() {
        String vtt = "WEBVTT\r\n\r\nNOTE Kommentar\r\nüber zwei Zeilen\r\n\r\n1\r\n00:00:01.000 --> 00:00:02.000\r\n"
                + "<v Anna>Erste Zeile</v>\r\n\r\n2\r\n00:00:02.000 --> 00:00:03.000\r\n2024\r\n";
        assertThat(VttText.toPlain(vtt)).isEqualTo("Erste Zeile 2024");
        assertThat(VttText.toPlain("")).isEmpty();
        assertThat(VttText.toPlain(null)).isEmpty();
    }

    @Test
    void removesSoundTagsOfAutomaticCaptions() {
        String vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nIn the worst hit [music] places [Musik] ,\n"
                + "[Applause] it is [Name] here\n";
        assertThat(VttText.toPlain(vtt)).isEqualTo("In the worst hit places, it is [Name] here");
    }

    /** NOTE, STYLE und REGION gelten nur am Anfang eines Blocks, nicht im Text eines Untertitels. */
    @Test
    void keepsCaptionTextThatLooksLikeADirective() {
        String vtt = "WEBVTT\n\nSTYLE\n::cue { color: red }\n\n00:00:01.000 --> 00:00:02.000\nNOTE THAT THIS\nIS IMPORTANT\n\n"
                + "00:00:02.000 --> 00:00:03.000\nTHE\nSTYLE\nMATTERS\n\n"
                + "NOTEBOOK\n00:00:03.000 --> 00:00:04.000\nNOTEBOOKS TOO\n";
        assertThat(VttText.toPlain(vtt)).isEqualTo("NOTE THAT THIS IS IMPORTANT THE STYLE MATTERS NOTEBOOKS TOO");
    }
}
