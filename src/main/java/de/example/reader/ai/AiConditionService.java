package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import de.example.reader.rules.CompiledCondition;
import de.example.reader.rules.CompiledRule;
import de.example.reader.rules.RuleSubject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Beantwortet KI-Bedingungen in Regeln (FA-K.11, FA-E.2.8) mit dem günstigen Modell, höchstens 20 Artikel je
 * Anfrage. Gefragt wird nur, wo die anderen Bedingungen das Ergebnis offenlassen. Antworten werden je
 * Beschreibung und Artikeltext gespeichert, damit „Testen“, „Auf vorhandene anwenden“ und ein erneuter Abruf
 * nichts kosten. Ohne Antwort trifft eine KI-Bedingung nicht zu: Bei Fehlern bleibt ein Artikel sichtbar.
 */
@Service
public class AiConditionService {

    /**
     * Ergebnis einer Prüfung.
     *
     * @param checked   beantwortete Fragen (je Artikel und Bedingung), auch aus dem Speicher
     * @param unchecked offene Fragen ohne Antwort, wegen Limit oder Fehler
     * @param problem   Grund für offene Fragen, sonst {@code null}
     */
    public record Result(int checked, int unchecked, String problem) {
        static final Result NONE = new Result(0, 0, null);
    }

    public static final int BATCH = 20;
    static final int SNIPPET_CHARS = 500;
    static final int MAX_TOKENS = 300;

    private static final Logger log = LoggerFactory.getLogger(AiConditionService.class);

    private final AiGateway gateway;
    private final AiResultStore store;
    private final Prompts prompts;
    private final JsonMapper json;

    public AiConditionService(AiGateway gateway, AiResultStore store, Prompts prompts, JsonMapper json) {
        this.gateway = gateway;
        this.store = store;
        this.prompts = prompts;
        this.json = json;
    }

    public static boolean anyAi(List<CompiledRule> rules) {
        return rules.stream().anyMatch(CompiledRule::hasAi);
    }

    /** Warum KI-Bedingungen gerade nicht geprüft werden können, sonst {@code null}. */
    public String unavailableReason() {
        AiSettings s = gateway.settings();
        if (!s.features().filterRules()) {
            return "KI-Bedingungen sind in den KI-Einstellungen ausgeschaltet.";
        }
        return gateway.availability(s).chatReason();
    }

    /**
     * Fragt das Modell nach den offenen KI-Bedingungen und trägt die Antworten in die Subjects ein.
     *
     * @param maxArticles höchstens so viele Artikel gehen an das Modell (gespeicherte Antworten zählen nicht)
     */
    public Result resolve(List<CompiledRule> rules, List<RuleSubject> subjects, Instant now, int maxArticles) {
        if (subjects.isEmpty() || !anyAi(rules)) {
            return Result.NONE;
        }
        Map<String, Set<RuleSubject>> questions = new LinkedHashMap<>();
        for (RuleSubject subject : subjects) {
            for (CompiledRule rule : rules) {
                for (CompiledCondition c : rule.openAiConditions(subject, now)) {
                    if (subject.aiVerdict(c.aiText()) == null) {
                        questions.computeIfAbsent(c.aiText(), k -> new LinkedHashSet<>()).add(subject);
                    }
                }
            }
        }
        int open = questions.values().stream().mapToInt(Set::size).sum();
        if (open == 0) {
            return Result.NONE;
        }
        String reason = unavailableReason();
        if (reason != null) {
            return new Result(0, open, reason);
        }
        String model = gateway.settings().effectiveCheapModel();
        int checked = 0;
        int sent = 0;
        String problem = null;
        for (Map.Entry<String, Set<RuleSubject>> question : questions.entrySet()) {
            String condition = question.getKey();
            Map<RuleSubject, String> hashes = new LinkedHashMap<>();
            question.getValue().forEach(subject -> hashes.put(subject, hash(condition, subject)));
            Map<String, AiResult> known = store.findAll(AiResultKind.FILTER, model, hashes.values());
            List<RuleSubject> missing = new ArrayList<>();
            for (Map.Entry<RuleSubject, String> e : hashes.entrySet()) {
                AiResult hit = known.get(e.getValue());
                if (hit != null) {
                    e.getKey().setAiVerdict(condition, "1".equals(hit.getContent()));
                    checked++;
                } else {
                    missing.add(e.getKey());
                }
            }
            for (int i = 0; i < missing.size() && problem == null; i += BATCH) {
                if (sent >= maxArticles) {
                    problem = "Nur " + maxArticles + " Artikel wurden dem Modell vorgelegt.";
                    break;
                }
                List<RuleSubject> batch = missing.subList(i, Math.min(missing.size(), i + BATCH));
                try {
                    boolean[] answers = ask(condition, batch);
                    for (int j = 0; j < batch.size(); j++) {
                        batch.get(j).setAiVerdict(condition, answers[j]);
                        store.saveSeparately(null, AiResultKind.FILTER, model, hashes.get(batch.get(j)),
                                answers[j] ? "1" : "0", null, null);
                    }
                    checked += batch.size();
                    sent += batch.size();
                } catch (AiException e) {
                    problem = e.getMessage();
                    log.warn("KI-Bedingung „{}“ nicht geprüft: {}", condition, e.getMessage());
                }
            }
            if (problem != null) {
                break;
            }
        }
        return new Result(checked, open - checked, problem);
    }

    private boolean[] ask(String condition, List<RuleSubject> batch) {
        StringBuilder articles = new StringBuilder();
        for (int i = 0; i < batch.size(); i++) {
            RuleSubject subject = batch.get(i);
            articles.append("<article nr=\"").append(i + 1).append("\">\n")
                    .append("Titel: ").append(Prompts.articleText(subject.title() == null ? "" : subject.title()))
                    .append("\n\n").append(Prompts.articleText(subject.aiSnippet(SNIPPET_CHARS)))
                    .append("\n</article>\n");
        }
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", gateway.settings().language()))),
                Message.user(prompts.render("filter", Map.of("condition", condition.replace("<", "‹"),
                        "articles", articles.toString().strip()))));
        ChatOptions options = new ChatOptions(MAX_TOKENS, 0, true);
        for (int attempt = 0; attempt < 2; attempt++) {
            boolean[] answers = parse(gateway.chat(messages, options, true).content(), batch.size());
            if (answers != null) {
                return answers;
            }
        }
        throw new AiException(AiException.Reason.INVALID_RESPONSE,
                "Das Modell hat keine gültige Antwort auf die KI-Bedingung geliefert.");
    }

    /** Prüft {@code {"matches": [1, 3]}}; {@code null} bei ungültiger Antwort. */
    boolean[] parse(String content, int count) {
        JsonNode root;
        try {
            String text = content == null ? "" : content.strip();
            if (text.startsWith("```")) {
                text = text.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
            }
            root = json.readTree(text);
        } catch (JacksonException e) {
            return null;
        }
        JsonNode matches = root == null ? null : root.path("matches");
        if (matches == null || !matches.isArray()) {
            return null;
        }
        boolean[] result = new boolean[count];
        for (JsonNode n : matches) {
            int nr;
            if (n.isNumber()) {
                nr = n.asInt();
            } else if (n.isString()) {
                try {
                    nr = Integer.parseInt(n.asString().strip());
                } catch (NumberFormatException e) {
                    return null;
                }
            } else {
                return null;
            }
            if (nr < 1 || nr > count) {
                return null;
            }
            result[nr - 1] = true;
        }
        return result;
    }

    private String hash(String condition, RuleSubject subject) {
        return AiResultStore.hash(prompts.template("filter"), condition, subject.title() == null ? "" : subject.title(),
                subject.aiSnippet(SNIPPET_CHARS));
    }
}
