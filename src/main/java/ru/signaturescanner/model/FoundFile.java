package ru.signaturescanner.model;

import java.nio.file.Path;
import java.time.Instant;

/** Неизменяемые метаданные файла, совпавшего с выбранной сигнатурой. */
public final class FoundFile {
    private final Path path;
    private final Signature signature;
    private final long size;
    private final Instant created;
    private final Instant modified;
    /** Создаёт результат с атрибутами файла. */
    public FoundFile(Path path, Signature signature, long size, Instant created, Instant modified) {
        this.path = path;
        this.signature = signature;
        this.size = size;
        this.created = created;
        this.modified = modified;
    }
    /** Возвращает полный путь к файлу. */
    public Path path() { return path; }
    /** Возвращает совпавшую сигнатуру. */
    public Signature signature() { return signature; }
    /** Возвращает размер файла в байтах. */
    public long size() { return size; }
    /** Возвращает время создания файла. */
    public Instant created() { return created; }
    /** Возвращает время изменения файла. */
    public Instant modified() { return modified; }
    /** Возвращает имя файла без пути к каталогу. */
    public String name() { return path.getFileName().toString(); }
}
