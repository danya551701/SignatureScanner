package ru.signaturescanner.service;

import ru.signaturescanner.model.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.*;

/** Читает ограниченное число байтов заголовка и выполняет поиск без перехода по символическим ссылкам. */
public final class FileScanner {
    /** Создаёт сканер, не хранящий состояние поиска. */
    public FileScanner() { }

    /**
     * Проверяет каталог или отдельный обычный файл, пропуская недоступные элементы.
     * @param root выбранный путь
     * @param signatures выбранные сигнатуры
     * @param recursive нужно ли обходить вложенные каталоги
     * @param cancelled условие отмены поиска
     * @param progress функция, получающая количество файлов, которые пытались проверить
     * @param warning функция для сообщений об ошибках доступа
     * @return совпадения и статистика поиска
     * @throws IOException если выбранный путь недоступен
     */
    public ScanResult scan(Path root, List<Signature> signatures, boolean recursive,
                           BooleanSupplier cancelled, LongConsumer progress,
                           Consumer<String> warning) throws IOException {
        root = root.toAbsolutePath().normalize();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Путь не является доступной папкой или обычным файлом: " + root);
        }
        List<Signature> selected = new java.util.ArrayList<>(signatures);
        int headerSize = selected.stream().mapToInt(Signature::end).max()
                .orElseThrow(() -> new IllegalArgumentException("Выберите хотя бы одну сигнатуру."));
        ScanVisitor visitor = new ScanVisitor(selected, headerSize, cancelled, progress, warning);
        Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class),
                recursive ? Integer.MAX_VALUE : 1, visitor);
        return new ScanResult(visitor.matches, visitor.scanned, visitor.skipped, cancelled.getAsBoolean());
    }

    /** Хранит изменяемые данные одного поиска. */
    private static final class ScanVisitor extends SimpleFileVisitor<Path> {
        private final List<Signature> selected;
        private final int headerSize;
        private final BooleanSupplier cancelled;
        private final LongConsumer progress;
        private final Consumer<String> warning;
        private final List<FoundFile> matches = new ArrayList<>();
        private long scanned;
        private long skipped;

        /** Создаёт объект для обхода файлов при поиске. */
        private ScanVisitor(List<Signature> selected, int headerSize, BooleanSupplier cancelled,
                            LongConsumer progress, Consumer<String> warning) {
            this.selected = selected;
            this.headerSize = headerSize;
            this.cancelled = cancelled;
            this.progress = progress;
            this.warning = warning;
        }

        /** Останавливает обход перед входом в каталог, если запрошена отмена. */
        @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            return next();
        }

        /** Проверяет только обычные файлы, не переходит по символическим ссылкам. */
        @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            if (cancelled.getAsBoolean()) return FileVisitResult.TERMINATE;
            if (!attrs.isRegularFile()) return next();
            scanned++;
            try {
                inspect(file, attrs);
            } catch (IOException | SecurityException ex) {
                recordFailure(file, ex);
            }
            progress.accept(scanned);
            return next();
        }

        /** Читает заголовок один раз и проверяет выбранные сигнатуры через Stream API. */
        private void inspect(Path file, BasicFileAttributes attrs) throws IOException {
            try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                byte[] buffer = new byte[headerSize];
                int length = 0;
                while (length < headerSize) {
                    int count = input.read(buffer, length, headerSize - length);
                    if (count < 0) break;
                    length += count;
                }
                byte[] header = length == headerSize ? buffer : Arrays.copyOf(buffer, length);
                selected.stream().filter(s -> SignatureMatcher.matches(header, s))
                        .map(s -> new FoundFile(file, s, attrs.size(), attrs.creationTime().toInstant(),
                                attrs.lastModifiedTime().toInstant()))
                        .forEach(matches::add);
            }
        }

        /** Учитывает ошибки доступа и продолжает обход остальных файлов. */
        @Override public FileVisitResult visitFileFailed(Path file, IOException ex) {
            recordFailure(file, ex);
            return next();
        }

        /** Обрабатывает ошибку при чтении содержимого каталога. */
        @Override public FileVisitResult postVisitDirectory(Path dir, IOException ex) {
            if (ex != null) recordFailure(dir, ex);
            return next();
        }

        /** Увеличивает счётчик ошибок и передаёт сообщение об ошибке. */
        private void recordFailure(Path path, Exception ex) {
            skipped++;
            warning.accept(path + ": " + ex.getMessage());
        }

        /** Определяет, нужно ли продолжать обход. */
        private FileVisitResult next() {
            return cancelled.getAsBoolean() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
        }
    }
}
