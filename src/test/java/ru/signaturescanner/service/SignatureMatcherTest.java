package ru.signaturescanner.service;

import org.junit.jupiter.api.Test;
import ru.signaturescanner.model.Signature;
import static org.junit.jupiter.api.Assertions.*;

/** Модульные тесты сравнения байтов и проверки ввода. */
class SignatureMatcherTest {
    /** Проверяет нормализацию HEX и совпадение при ненулевом смещении. */
    @Test void offsetAndNormalization() {
        Signature s = new Signature(0, "Test", 1, "4d 5a");
        assertEquals("4D5A", s.hex());
        assertTrue(SignatureMatcher.matches(new byte[]{0, 0x4d, 0x5a}, s));
        assertFalse(SignatureMatcher.matches(new byte[]{0x4d, 0x5a, 0}, s));
        assertFalse(SignatureMatcher.matches(new byte[]{0, 0x4d}, s));
    }
    /** Проверяет отклонение неверных сигнатур и смещений. */
    @Test void invalidSignature() {
        assertThrows(IllegalArgumentException.class, () -> new Signature(0, "x", 0, "ZZ"));
        assertThrows(IllegalArgumentException.class, () -> new Signature(0, "x", 0, "A"));
        assertThrows(IllegalArgumentException.class, () -> new Signature(0, "x", -1, "AB"));
        assertThrows(IllegalArgumentException.class, () -> new Signature(0, "x", Signature.MAX_HEADER, "AB"));
    }
}
