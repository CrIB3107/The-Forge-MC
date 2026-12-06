package com.theforgemc.core;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Base de datos SQLite local (un solo archivo dentro de la carpeta del plugin).
 * Paper ya incluye el driver, así que el usuario no instala ni configura nada.
 * Todas las consultas posteriores se ejecutan en un hilo dedicado para no bloquear el servidor.
 */
public final class DataManager {

    /** Versión actual del esquema. Se incrementa cuando una fase añada tablas. */
    private static final int SCHEMA_VERSION = 2;

    @FunctionalInterface
    public interface SqlTask<T> {
        T run(Connection connection) throws SQLException;
    }

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private Connection connection;
    private ExecutorService executor;
    private int schemaVersion = -1;

    public DataManager(JavaPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    public boolean init() {
        try {
            File folder = plugin.getDataFolder();
            if (!folder.exists() && !folder.mkdirs()) {
                plugin.getLogger().severe("No se pudo crear la carpeta del plugin.");
                return false;
            }
            File dbFile = new File(folder, config.databaseFile());

            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                st.execute("PRAGMA foreign_keys=ON");
                st.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            }
            migrate();

            executor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "TheForgeMC-DB");
                t.setDaemon(true);
                return t;
            });
            return true;
        } catch (ClassNotFoundException e) {
            plugin.getLogger().severe("Driver SQLite no disponible en este servidor: " + e.getMessage());
        } catch (SQLException e) {
            plugin.getLogger().severe("Error al abrir la base de datos: " + e.getMessage());
        }
        return false;
    }

    private void migrate() throws SQLException {
        int stored = 0;
        try (PreparedStatement ps = connection.prepareStatement("SELECT value FROM meta WHERE key = 'schema_version'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                stored = Integer.parseInt(rs.getString(1));
            }
        }
        int current = stored;

        // v2 (Fase 3): registro de bloques sustituidos por yacimientos, para restaurarlos tras un cierre inesperado
        if (current < 2) {
            try (Statement st = connection.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS deposit_journal ("
                        + "world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, "
                        + "original TEXT NOT NULL, created INTEGER NOT NULL, "
                        + "PRIMARY KEY (world, x, y, z))");
            }
            current = 2;
        }
        // Las migraciones futuras se añadirán aquí: if (current < 3) { ...; current = 3; }

        if (current != stored) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO meta (key, value) VALUES ('schema_version', ?) "
                            + "ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
                ps.setString(1, String.valueOf(current));
                ps.executeUpdate();
            }
        }
        this.schemaVersion = current;
    }

    /** Ejecuta una tarea SQL fuera del hilo principal. */
    public <T> CompletableFuture<T> submit(SqlTask<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (executor == null || executor.isShutdown()) {
            future.completeExceptionally(new IllegalStateException("Base de datos cerrada"));
            return future;
        }
        executor.execute(() -> {
            try {
                future.complete(task.run(connection));
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future;
    }

    public boolean isHealthy() {
        try {
            return connection != null && !connection.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public void close() {
        if (executor != null) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                plugin.getLogger().warning("Error al cerrar la base de datos: " + e.getMessage());
            }
        }
    }
}
