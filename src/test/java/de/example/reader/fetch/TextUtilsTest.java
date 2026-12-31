package de.example.reader.fetch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextUtilsTest {

    /** Ein Emoji besteht aus zwei UTF-16-Einheiten; halbiert erscheint es als „�“ oder „?“. */
    @Test
    void neverCutsAnEmojiInHalf() {
        assertThat(TextUtils.limit("ab😀cd", 3)).isEqualTo("ab");
        assertThat(TextUtils.limit("ab😀cd", 4)).isEqualTo("ab😀");
        assertThat(TextUtils.limit("abcd", 3)).isEqualTo("abc");
        assertThat(TextUtils.limit(null, 3)).isNull();
        assertThat(TextUtils.truncateAtWord("漢字漢字😀漢字漢字", 6)).isEqualTo("漢字漢字…");
        assertThat(TextUtils.truncateAtWord("eins zwei drei", 11)).isEqualTo("eins zwei…");
    }
}
