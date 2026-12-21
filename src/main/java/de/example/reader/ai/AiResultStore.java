package de.example.reader.ai;

import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import de.example.reader.fetch.TextUtils;
import de.example.reader.repository.AiResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;

/** Zwischenspeicher für Chat-Ergebnisse: Art, Modell und Eingabe-Hash bestimmen das Ergebnis. */
@Service
public class AiResultStore {

    private final AiResultRepository results;
    private final Clock clock;

    public AiResultStore(AiResultRepository results, Clock clock) {
        this.results = results;
        this.clock = clock;
    }

    /** Hash über alle Teile der Eingabe, getrennt durch ein Zeichen, das in Texten nicht vorkommt. */
    public static String hash(String... parts) {
        return TextUtils.sha256(String.join("\u0000", parts));
    }

    @Transactional(readOnly = true)
    public Optional<AiResult> find(AiResultKind kind, String model, String inputHash) {
        return results.findFirstByKindAndModelAndInputHashOrderByIdDesc(kind, model, inputHash);
    }

    @Transactional
    public AiResult save(Long articleId, AiResultKind kind, String model, String inputHash, String content,
                         OpenAiCompatibleClient.ChatResult chat) {
        return results.save(new AiResult(articleId, kind, model, inputHash, content, chat.tokensIn(), chat.tokensOut(),
                clock.instant()));
    }
}
