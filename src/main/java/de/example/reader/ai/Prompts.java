package de.example.reader.ai;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prompt-Vorlagen aus {@code src/main/resources/prompts/} mit Platzhaltern {@code {{name}}}. Artikeltexte
 * stehen dort in {@code <article>}-Tags; {@link #articleText} sorgt dafür, dass ein Text die Tags nicht
 * schließen kann.
 */
@Component
public class Prompts {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public String render(String name, Map<String, String> values) {
        String template = cache.computeIfAbsent(name, Prompts::load);
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String value = values.get(m.group(1));
            if (value == null) {
                throw new IllegalArgumentException("Platzhalter ohne Wert: " + m.group(1));
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Vorlage selbst, für den Eingabe-Hash: eine geänderte Vorlage ergibt neue Ergebnisse. */
    public String template(String name) {
        return cache.computeIfAbsent(name, Prompts::load);
    }

    /** Text für die Stelle zwischen {@code <article>} und {@code </article>}. */
    public static String articleText(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("(?i)<\\s*/?\\s*article", "‹article");
    }

    private static String load(String name) {
        ClassPathResource resource = new ClassPathResource("prompts/" + name + ".txt");
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").strip();
        } catch (IOException e) {
            throw new UncheckedIOException("Prompt-Vorlage fehlt: " + name, e);
        }
    }
}
