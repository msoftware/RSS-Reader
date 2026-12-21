package de.example.reader.ai;

import de.example.reader.domain.ReadingSignalType;
import de.example.reader.repository.ReadingSignalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;

/**
 * Sammelt Lesesignale für „Wichtig für dich“ (FA-K.9), nur solange die Funktion eingeschaltet ist. Die Signale
 * bleiben in der lokalen Datenbank und gehen nie an einen Anbieter.
 */
@Service
public class SignalService {

    public static final int MAX_SIGNALS = 500;

    private final ReadingSignalRepository signals;
    private final AiSettingsService settings;
    private final Clock clock;

    public SignalService(ReadingSignalRepository signals, AiSettingsService settings, Clock clock) {
        this.signals = signals;
        this.settings = settings;
        this.clock = clock;
    }

    public boolean collecting() {
        AiSettings s = settings.get();
        return s.enabled() && s.features().ranking();
    }

    /** Speichert Signale einer Art; ohne eingeschaltete Funktion passiert nichts. Liefert die Anzahl neuer. */
    @Transactional
    public int record(Collection<Long> articleIds, ReadingSignalType type) {
        if (articleIds.isEmpty() || !collecting()) {
            return 0;
        }
        return signals.add(articleIds, type.name(), clock.instant());
    }

    @Transactional
    public int record(Long articleId, ReadingSignalType type) {
        return record(List.of(articleId), type);
    }
}
