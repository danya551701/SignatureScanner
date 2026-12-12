package ru.signaturescanner.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.signaturescanner.model.Signature;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** Интеграционные тесты работы с SQLite. */
class SignatureRepositoryTest {
    @TempDir Path temp;
    /** Проверяет добавление, чтение, изменение, удаление и сохранность данных после повторного открытия. */
    @Test void crudAndPersistence() throws Exception {
        Path db = temp.resolve("test.db");
        SignatureRepository repo = new SignatureRepository(db);
        assertEquals(6, repo.findAll().size());
        repo.add(new Signature(0, "Custom", 2, "ABCD"));
        Signature s = new SignatureRepository(db).findAll().stream()
                .filter(p -> p.name().equals("Custom")).findFirst().orElseThrow(IllegalStateException::new);
        repo.update(new Signature(s.id(), "Updated", 0, "AABB"));
        assertTrue(repo.findAll().stream().anyMatch(p -> p.name().equals("Updated")));
        repo.delete(s.id());
        assertEquals(6, new SignatureRepository(db).findAll().size());
    }
}
