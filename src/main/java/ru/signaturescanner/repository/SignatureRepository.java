package ru.signaturescanner.repository;

import ru.signaturescanner.model.Signature;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Работа с SQLite через подготовленные запросы и кратковременные подключения. */
public final class SignatureRepository {
    private final String url;

    /** Создаёт каталог базы данных и инициализирует базу при первом запуске. */
    public SignatureRepository(Path file) throws IOException, SQLException {
        Path absolute = file.toAbsolutePath();
        Files.createDirectories(absolute.getParent());
        url = "jdbc:sqlite:" + absolute;
        initialize();
    }

    /** Открывает новое подключение к базе данных. */
    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url);
    }

    /** Добавляет стандартные сигнатуры только при первой инициализации, не восстанавливая удалённые записи. */
    private void initialize() throws SQLException {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            c.setAutoCommit(false);
            st.executeUpdate("CREATE TABLE IF NOT EXISTS signatures (id INTEGER PRIMARY KEY, "
                    + "name TEXT NOT NULL, offset INTEGER NOT NULL, hex TEXT NOT NULL, UNIQUE(name, offset, hex))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            boolean initialized;
            try (ResultSet rs = st.executeQuery("SELECT value FROM settings WHERE key='seeded'")) {
                initialized = rs.next();
            }
            if (!initialized) {
                for (Signature s : defaults()) insert(c, s);
                st.executeUpdate("INSERT INTO settings VALUES ('seeded', '1')");
            }
            c.commit();
        }
    }

    /** Возвращает стандартные сигнатуры исполняемых файлов. */
    private List<Signature> defaults() {
        return java.util.Arrays.asList(new Signature(0, "DOS / Windows (MZ)", 0, "4D5A"),
                new Signature(0, "Linux / Unix ELF", 0, "7F454C46"),
                new Signature(0, "Mach-O 32-bit LE", 0, "CEFAEDFE"),
                new Signature(0, "Mach-O 64-bit LE", 0, "CFFAEDFE"),
                new Signature(0, "Mach-O 32-bit BE", 0, "FEEDFACE"),
                new Signature(0, "Mach-O 64-bit BE", 0, "FEEDFACF"));
    }

    /** Возвращает все сигнатуры в порядке их названий. */
    public List<Signature> findAll() throws SQLException {
        List<Signature> list = new ArrayList<>();
        try (Connection c = connect(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, name, offset, hex FROM signatures ORDER BY name, id")) {
            while (rs.next()) list.add(new Signature(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getString(4)));
        }
        return list;
    }

    /** Добавляет сигнатуру через подготовленный SQL-запрос. */
    public void add(Signature signature) throws SQLException {
        try (Connection c = connect()) { insert(c, signature); }
    }

    /** Добавляет запись через переданное подключение. */
    private void insert(Connection c, Signature signature) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO signatures(name, offset, hex) VALUES (?, ?, ?)")) {
            bind(ps, signature);
            ps.executeUpdate();
        }
    }

    /** Обновляет редактируемые поля сигнатуры. */
    public void update(Signature signature) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
                "UPDATE signatures SET name=?, offset=?, hex=? WHERE id=?")) {
            bind(ps, signature);
            ps.setLong(4, signature.id());
            ps.executeUpdate();
        }
    }

    /** Удаляет сигнатуру по идентификатору в базе. */
    public void delete(long id) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("DELETE FROM signatures WHERE id=?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    /** Подставляет три редактируемых поля в заданном порядке. */
    private void bind(PreparedStatement ps, Signature signature) throws SQLException {
        ps.setString(1, signature.name());
        ps.setInt(2, signature.offset());
        ps.setString(3, signature.hex());
    }
}
