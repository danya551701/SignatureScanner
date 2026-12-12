package ru.signaturescanner.model;


import java.util.Locale;
import java.util.Objects;

/** Именованная последовательность байтов с заданным смещением от начала файла. */
public final class Signature {
    private final long id;
    private final String name;
    private final int offset;
    private final String hex;
    /** Возвращает идентификатор в базе данных. */
    public long id() { return id; }
    /** Возвращает название сигнатуры. */
    public String name() { return name; }
    /** Возвращает смещение в байтах. */
    public int offset() { return offset; }
    /** Возвращает нормализованную HEX-строку. */
    public String hex() { return hex; }
    /** Максимальная позиция проверяемого байта (1 МиБ). */
    public static final int MAX_HEADER = 1024 * 1024;

    /** Проверяет и нормализует сигнатуру перед сохранением в базе. */
    public Signature(long id, String name, int offset, String hex) {
        name = Objects.requireNonNull(name, "Название").trim();
        hex = Objects.requireNonNull(hex, "Сигнатура").replaceAll("\\s+", "")
                .toUpperCase(Locale.ROOT);
        if (name.isEmpty() || name.length() > 100) {
            throw new IllegalArgumentException("Название: от 1 до 100 символов.");
        }
        if (hex.isEmpty() || hex.length() % 2 != 0 || !hex.matches("[0-9A-F]+")) {
            throw new IllegalArgumentException("Введите пары HEX-символов, например 4D 5A.");
        }
        if (offset < 0 || (long) offset + hex.length() / 2 > MAX_HEADER) {
            throw new IllegalArgumentException("Сигнатура должна помещаться в первые 1 МиБ файла.");
        }
        this.id = id;
        this.name = name;
        this.offset = offset;
        this.hex = hex;
    }

    /** Преобразует нормализованную HEX-строку в байты. @return байты сигнатуры */
    public byte[] bytes() {
        byte[] result = new byte[hex.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }

    /** Возвращает позицию сразу после сигнатуры. @return необходимый размер заголовка */
    public int end() {
        return offset + hex.length() / 2;
    }

    /** Разделяет байты сигнатуры пробелами. @return строка для отображения */
    public String displayHex() {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < hex.length(); i += 2) {
            if (i > 0) result.append(' ');
            result.append(hex, i, i + 2);
        }
        return result.toString();
    }

    /** Формирует краткое описание сигнатуры. @return название и сигнатура */
    @Override public String toString() {
        return name + " | " + displayHex() + " | +" + offset;
    }
}
