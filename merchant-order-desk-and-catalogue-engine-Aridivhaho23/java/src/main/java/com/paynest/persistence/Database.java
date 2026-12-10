package com.paynest.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Small JDBC connection boundary. The embedded H2 file can later be replaced by a managed DB. */
public final class Database {
    private final String jdbcUrl;
    private final String username;
    private final String password;

    public Database(String jdbcUrl, String username, String password) {
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
    }

    public static Database file(Path dataDirectory) {
        try {
            Files.createDirectories(dataDirectory);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot create PayNest data directory: " + dataDirectory, ex);
        }
        String path = dataDirectory.resolve("paynest").toAbsolutePath().toString().replace('\\', '/');
        return new Database("jdbc:h2:file:" + path + ";DB_CLOSE_ON_EXIT=FALSE", "sa", "");
    }

    public Connection open() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, username, password);
    }

    public void initializeSchemaFromClasspath() {
        try (var input = Database.class.getResourceAsStream("/db/schema.sql")) {
            if (input == null) throw new IllegalStateException("Missing /db/schema.sql");
            String schema = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            schema = schema.lines().filter(line -> !line.stripLeading().startsWith("--"))
                    .collect(java.util.stream.Collectors.joining("\n"));
            try (Connection connection = open()) {
                for (String statement : schema.split(";")) {
                    String sql = statement.strip();
                    if (!sql.isEmpty() && !sql.startsWith("--")) {
                        try (var command = connection.createStatement()) { command.execute(sql); }
                    }
                }
            }
        } catch (IOException | SQLException ex) {
            throw new IllegalStateException("Could not initialize PayNest database schema", ex);
        }
    }
}
