package ru.signaturescanner.service;

import ru.signaturescanner.model.Signature;

/** Сравнение байтов независимо от интерфейса и базы данных. */
public final class SignatureMatcher {
    /** Запрещает создание экземпляров вспомогательного класса. */
    private SignatureMatcher() { }

    /**
     * Проверяет сигнатуру по заданному смещению независимо от имени файла.
     * @param header байты, прочитанные из начала файла
     * @param signature искомая сигнатура
     * @return true, если все байты сигнатуры совпадают
     */
    public static boolean matches(byte[] header, Signature signature) {
        if (header.length < signature.end()) {
            return false;
        }
        byte[] expected = signature.bytes();
        for (int i = 0; i < expected.length; i++) {
            if (header[signature.offset() + i] != expected[i]) return false;
        }
        return true;
    }
}
