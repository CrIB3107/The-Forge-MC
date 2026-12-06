package com.theforgemc;

import com.theforgemc.command.TfCommand;
import com.theforgemc.compat.FloodgateHook;
import com.theforgemc.core.ConfigManager;
import com.theforgemc.core.DataManager;
import com.theforgemc.core.LangManager;
import com.theforgemc.mineral.MineralItemFactory;
import com.theforgemc.mineral.MineralManager;
import com.theforgemc.mining.DropManager;
import com.theforgemc.mining.MiningListener;
import com.theforgemc.mining.MiningManager;
import com.theforgemc.mining.PickaxeManager;
import com.theforgemc.ore.DepositManager;
import com.theforgemc.ore.OreFamilyManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

/**
 * Clase principal de The Forge MC.
 * Fase 1: configuración, mensajes, base de datos local, detección de Bedrock y comandos base.
 * Fase 2: catálogo de minerales y entrega con /tf give.
 * Fase 3: yacimientos temporales, minería con barra de progreso y botín.
 */
public final class TheForgeMCPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private LangManager lang;
    private DataManager data;
    private FloodgateHook floodgate;
    private MineralManager minerals;
    private MineralItemFactory mineralItems;
    private OreFamilyManager families;
    private PickaxeManager pickaxes;
    private DropManager drops;
    private DepositManager deposits;
    private MiningManager mining;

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

        minerals = new MineralManager(this);
        minerals.load();
        mineralItems = new MineralItemFactory(this);

        families = new OreFamilyManager(this);
        families.load();
        pickaxes = new PickaxeManager(this);
        pickaxes.load();
        drops = new DropManager(this);

        deposits = new DepositManager(this);
        mining = new MiningManager(this);
        getServer().getPluginManager().registerEvents(new MiningListener(this), this);
        deposits.start();
        mining.start();

        PluginCommand command = Objects.requireNonNull(getCommand("tf"), "Comando 'tf' no declarado en plugin.yml");
        TfCommand executor = new TfCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        getLogger().info("The Forge MC " + getPluginMeta().getVersion() + " activado."
                + (floodgate.isAvailable() ? " Floodgate detectado." : ""));
    }

    @Override
    public void onDisable() {
        // Orden importante: primero sesiones y yacimientos (restauran bloques y vacían el journal)
        // y solo después se cierra la base de datos.
        if (mining != null) {
            mining.shutdown();
        }
        if (deposits != null) {
            deposits.shutdown();
        }
        if (data != null) {
            data.close();
        }
    }

    /** Recarga config.yml, lang.yml, minerales, familias y picos (no reinicia la base de datos). */
    public void reloadAll() {
        configManager.load();
        lang.load();
        minerals.load();
        families.load();
        pickaxes.load();
    }

    public ConfigManager config() { return configManager; }
    public LangManager lang() { return lang; }
    public DataManager data() { return data; }
    public FloodgateHook floodgate() { return floodgate; }
    public MineralManager minerals() { return minerals; }
    public MineralItemFactory mineralItems() { return mineralItems; }
    public OreFamilyManager families() { return families; }
    public PickaxeManager pickaxes() { return pickaxes; }
    public DropManager drops() { return drops; }
    public DepositManager deposits() { return deposits; }
    public MiningManager mining() { return mining; }
}
