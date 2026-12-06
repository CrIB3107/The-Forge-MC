package com.theforgemc.mining;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.core.LangManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Niveles de pico. Un pico de The Forge lleva su nivel en el PDC. Los picos vanilla (sin datos)
 * cuentan como el nivel configurado en 'vanilla-pickaxe-level' (0 = no sirven).
 * En la Fase 4 se añadirán la compra (/tf picos), mejoras y progresión.
 */
public final class PickaxeManager {

    public record PickaxeLevel(int level, String displayName, Material material, double speed, TextColor color) { }

    private final TheForgeMCPlugin plugin;
    private final NamespacedKey levelKey;
    private final TreeMap<Integer, PickaxeLevel> levels = new TreeMap<>();
    private int vanillaLevel = 1;

    public PickaxeManager(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
        this.levelKey = new NamespacedKey(plugin, "pickaxe_level");
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "pickaxes.yml");
        if (!file.exists()) {
            plugin.saveResource("pickaxes.yml", false);
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        vanillaLevel = Math.max(0, yaml.getInt("vanilla-pickaxe-level", 1));

        levels.clear();
        ConfigurationSection section = yaml.getConfigurationSection("levels");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection s = section.getConfigurationSection(key);
                int level;
                try {
                    level = Integer.parseInt(key);
                } catch (NumberFormatException e) {
                    level = -1;
                }
                if (s == null || level < 1) {
                    plugin.getLogger().warning("[pickaxes.yml] nivel inválido '" + key + "' (se ignora).");
                    continue;
                }
                Material material = Material.matchMaterial(String.valueOf(s.getString("material")));
                if (material == null || !material.isItem() || material.isAir()) {
                    plugin.getLogger().warning("[pickaxes.yml] nivel " + level + ": material inválido (se ignora).");
                    continue;
                }
                double speed = s.getDouble("speed", 1.0);
                if (speed <= 0) {
                    plugin.getLogger().warning("[pickaxes.yml] nivel " + level + ": 'speed' debe ser > 0 (se ignora).");
                    continue;
                }
                NamedTextColor color = NamedTextColor.NAMES.value(String.valueOf(s.getString("color", "white")).toLowerCase(Locale.ROOT));
                levels.put(level, new PickaxeLevel(level, s.getString("display-name", "Pico nivel " + level),
                        material, speed, color != null ? color : NamedTextColor.WHITE));
            }
        }
        plugin.getLogger().info("Niveles de pico cargados: " + levels.size());
    }

    public int maxLevel() {
        return levels.isEmpty() ? 0 : levels.lastKey();
    }

    public PickaxeLevel level(int level) {
        return levels.get(level);
    }

    /** Nivel de minería del objeto (0 si no es un pico válido). */
    public int levelOf(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return 0;
        }
        if (item.hasItemMeta()) {
            Integer stored = item.getItemMeta().getPersistentDataContainer().get(levelKey, PersistentDataType.INTEGER);
            if (stored != null) {
                return stored;
            }
        }
        return item.getType().name().endsWith("_PICKAXE") ? vanillaLevel : 0;
    }

    /** Multiplicador de velocidad del pico (1.0 para picos vanilla). */
    public double speedOf(ItemStack item) {
        int level = levelOf(item);
        PickaxeLevel data = levels.get(level);
        if (data != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(levelKey, PersistentDataType.INTEGER)) {
            return data.speed();
        }
        return 1.0;
    }

    public ItemStack create(int level) {
        PickaxeLevel data = levels.get(level);
        if (data == null) {
            return null;
        }
        LangManager lang = plugin.lang();
        ItemStack item = new ItemStack(data.material());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(data.displayName(), data.color()).decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>();
        lore.add(lang.component("pickaxe-lore-level", "level", String.valueOf(level)).decoration(TextDecoration.ITALIC, false));
        lore.add(lang.component("pickaxe-lore-speed", "speed", com.theforgemc.mineral.MineralItemFactory.formatNumber(data.speed()))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        meta.setUnbreakable(true); // la durabilidad se decide en la Fase 4
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        if (level >= 5) {
            meta.setEnchantmentGlintOverride(true);
        }
        meta.getPersistentDataContainer().set(levelKey, PersistentDataType.INTEGER, level);
        item.setItemMeta(meta);
        return item;
    }
}
