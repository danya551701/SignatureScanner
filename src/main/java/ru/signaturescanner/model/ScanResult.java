package ru.signaturescanner.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Неизменяемый результат поиска: одна строка соответствует одному совпадению файла и сигнатуры. */
public final class ScanResult {
    private final List<FoundFile> matches;
    private final long scanned;
    private final long skipped;
    private final boolean cancelled;
    /** Копирует список результатов для защиты от внешних изменений. */
    public ScanResult(List<FoundFile> matches, long scanned, long skipped, boolean cancelled) {
        this.matches = Collections.unmodifiableList(new ArrayList<>(matches));
        this.scanned = scanned;
        this.skipped = skipped;
        this.cancelled = cancelled;
    }
    /** Возвращает неизменяемый список совпадений. */
    public List<FoundFile> matches() { return matches; }
    /** Возвращает количество файлов, которые пытались проверить. */
    public long scanned() { return scanned; }
    /** Возвращает количество ошибок доступа. */
    public long skipped() { return skipped; }
    /** Показывает, была ли запрошена отмена. */
    public boolean cancelled() { return cancelled; }
}
