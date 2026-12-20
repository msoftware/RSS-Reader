package de.example.reader.service;

import java.util.Map;

/** Ungelesen-Zähler je Abo, je Feed-Ordner und gesamt (FA-3.2) sowie die Zahl der Artikel mit Stern. */
public record UnreadCounts(Map<Long, Long> feeds, Map<Long, Long> folders, long total, long starred) {
}
