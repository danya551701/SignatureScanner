package ru.signaturescanner.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.signaturescanner.model.*;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Проверки сравнения байтов, обхода каталогов и обработки ошибок на тестовых файлах. */
class FileScannerTest {
    @TempDir Path temp;
    private final Signature mz = new Signature(1, "MZ", 0, "4D 5A");
    private final Signature elf = new Signature(2, "ELF", 0, "7F454C46");

    /** Проверяет совпадение независимо от расширения, исключая короткие файлы и ложные совпадения. */
    @Test void matchesContentNotExtension() throws Exception {
        Files.write(temp.resolve("renamed.txt"), new byte[]{0x4d, 0x5a, 0});
        Files.write(temp.resolve("fake.exe"), "not executable".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.write(temp.resolve("short.bin"), new byte[]{0x4d});
        Files.createFile(temp.resolve("empty.bin"));
        ScanResult result = scan(temp, true);
        assertEquals(4, result.scanned());
        assertEquals(1, result.matches().size());
        assertEquals("renamed.txt", result.matches().get(0).name());
        assertEquals(3, result.matches().get(0).size());
    }

    /** Проверяет поиск с обходом вложенных каталогов и без него. */
    @Test void recursion() throws Exception {
        Path nested = Files.createDirectory(temp.resolve("sub"));
        Files.write(nested.resolve("elf"), elf.bytes());
        assertEquals(0, scan(temp, false).matches().size());
        assertEquals(1, scan(temp, true).matches().size());
    }

    /** Проверяет выбор одного файла и его метаданные. */
    @Test void singleFile() throws Exception {
        Path file = Files.write(temp.resolve("sample"), mz.bytes());
        FoundFile match = scan(file, false).matches().get(0);
        assertEquals(file, match.path());
        assertNotNull(match.modified());
    }

    /** Проверяет неверный путь и отсутствие выбранных сигнатур. */
    @Test void invalidParameters() {
        assertThrows(java.io.IOException.class, () -> scan(temp.resolve("missing"), true));
        assertThrows(IllegalArgumentException.class, () -> new FileScanner().scan(temp, java.util.Collections.emptyList(), true,
                () -> false, n -> {}, m -> {}));
    }

    /** Проверяет остановку поиска по запросу. */
    @Test void cancellation() throws Exception {
        Files.write(temp.resolve("sample"), mz.bytes());
        ScanResult result = new FileScanner().scan(temp, java.util.Arrays.asList(mz), true, () -> true, n -> {}, m -> {});
        assertTrue(result.cancelled());
        assertEquals(0, result.scanned());
    }

    /** Проверяет поиск по двум поддерживаемым сигнатурам. */
    private ScanResult scan(Path root, boolean recursive) throws Exception {
        return new FileScanner().scan(root, java.util.Arrays.asList(mz, elf), recursive, () -> false, n -> {}, m -> {});
    }
}
