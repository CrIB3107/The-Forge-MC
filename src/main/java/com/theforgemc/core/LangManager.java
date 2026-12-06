package com.theforgemc.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Mensajes traducibles (lang.yml) con formato MiniMessage.
 * Los textos faltantes en el archivo del servidor se completan con los del .jar.
 */
public final class LangManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private FileConfiguration lang;

    public LangManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "lang.yml");
        if (!file.exists()) {
            plugin.saveResource("lang.yml", false);
        }
        lang = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource("lang.yml")) {
            if (in != null) {
                lang.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo leer lang.yml embebido: " + e.getMessage());
        }
    }

    /** Texto crudo de una clave. */
    public String raw(String key) {
        return lang.getString(key, "<red>[falta mensaje: " + key + "]");
    }

    /**
     * Construye un mensaje. {@code placeholders} se pasa como pares clave, valor.
     * Ejemplo: component("info-version", "version", "0.1.0")
     */
    public Component component(String key, String... placeholders) {
        String text = raw(key).replace("{prefix}", lang.getString("prefix", ""));
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }
        return MM.deserialize(text);
    }

    public void send(CommandSender to, String key, String... placeholders) {
        to.sendMessage(component(key, placeholders));
    }
}
