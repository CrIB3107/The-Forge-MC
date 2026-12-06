package com.theforgemc.core;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Acceso tipado a config.yml. Los valores ausentes usan el config.yml embebido como respaldo. */
public final class ConfigManager {

    private final JavaPlugin plugin;
    private FileConfiguration config;
    private Settings settings;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        this.config = plugin.getConfig();
        this.settings = new Settings(config);
    }

    public Settings settings() {
        return settings;
    }

    public boolean debug() {
        return config.getBoolean("debug", false);
    }

    public String databaseFile() {
        return config.getString("database.file", "data.db");
    }

    /** Tamaño del paso para resolver multiplicadores con rango (0 = continuo). */
    public double multiplierStep() {
        return Math.max(0.0, config.getDouble("minerals.multiplier-step", 0.05));
    }
}
