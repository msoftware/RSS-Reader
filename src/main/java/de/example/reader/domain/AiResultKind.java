package de.example.reader.domain;

/** Art eines gespeicherten Chat-Ergebnisses. */
public enum AiResultKind {
    SUMMARY, TRANSLATION, DIGEST, ANSWER,
    /** Antwort auf eine KI-Bedingung in Regeln (FA-K.11): "1" trifft zu, "0" nicht. */
    FILTER,
    /** Einschätzung, ob ein Artikel von einer KI geschrieben wurde (JSON). */
    AUTHORSHIP
}
