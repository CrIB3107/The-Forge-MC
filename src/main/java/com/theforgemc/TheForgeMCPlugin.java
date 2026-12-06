package com.theforgemc;

import com.theforgemc.command.TfCommand;
import com.theforgemc.compat.FloodgateHook;
import com.theforgemc.core.ConfigManager;
import com.theforgemc.core.DataManager;
import com.theforgemc.core.LangManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

/**
 * Clase principal de The Forge MC.
 * Fase 1: configuración, mensajes, base de datos local, detección de Bedrock y comandos base.
 */
public final class TheForgeMCPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private LangManager lang;
    private DataManager data;
    private FloodgateHook floodgate;

    @Override
    public void onEnable() {
        configManager = new ConfigManager(this);
        configManager.load();

        lang = new LangManager(this);
        lang.load();

        data = new DataManager(this, configManager);
        if (!data.init()) {
            getLogger().severe("No se pudo iniciar la base de datos. Desactivando el plugin.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        floodgate = new FloodgateHook(this);

        PluginCommand command = Objects.requireNonNull(getCommand("tf"), "Comando 'tf' no declarado en plugin.yml");
        TfCommand executor = new TfCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        getLogger().info("The Forge MC " + getPluginMeta().getVersion() + " activado."
                + (floodgate.isAvailable() ? " Floodgate detectado." : ""));
    }

    @Override
    public void onDisable() {
        if (data != null) {
            data.close();
        }
    }

    /** Recarga config.yml y lang.yml (no reinicia la base de datos). */
    public void reloadAll() {
        configManager.load();
        lang.load();
    }

    public ConfigManager config() { return configManager; }
    public LangManager lang() { return lang; }
    public DataManager data() { return data; }
    public FloodgateHook floodgate() { return floodgate; }
}
