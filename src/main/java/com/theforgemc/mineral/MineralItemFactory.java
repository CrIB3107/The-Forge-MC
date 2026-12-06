package com.theforgemc.mineral;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.core.LangManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Crea y lee los ítems de mineral. Los datos viven en el Persistent Data Container
 * (el lore es solo visual): id del mineral y multiplicador ya resuelto.
 */
public final class MineralItemFactory {

    private final TheForgeMCPlugin plugin;
    private final NamespacedKey idKey;
    private final NamespacedKey multiplierKey;

    public MineralItemFactory(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "mineral_id");
        this.multiplierKey = new NamespacedKey(plugin, "mineral_multiplier");
    }

    // ---- creación ----

    /** Crea un mineral resolviendo el multiplicador al azar dentro de su rango. */
    public ItemStack create(Mineral mineral, int amount) {
        return create(mineral, amount, roll(mineral));
    }

    public ItemStack create(Mineral mineral, int amount, double multiplier) {
        ItemStack item = new ItemStack(mineral.material(), Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text(mineral.displayName(), mineral.color())
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(buildLore(mineral, multiplier));
        if (mineral.rarity().ordinal() >= Rarity.EPIC.ordinal()) {
            meta.setEnchantmentGlintOverride(true);
        }

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(idKey, PersistentDataType.STRING, mineral.id());
        pdc.set(multiplierKey, PersistentDataType.DOUBLE, multiplier);

        item.setItemMeta(meta);
        return item;
    }

    /**
     * Resuelve el multiplicador de un mineral con rango. Se redondea a pasos configurables
     * (minerals.multiplier-step) para que los ítems con el mismo valor se apilen.
     */
    public double roll(Mineral mineral) {
        if (mineral.isFixedMultiplier()) {
            return mineral.multiplierMin();
        }
        double min = mineral.multiplierMin();
        double max = mineral.multiplierMax();
        double step = plugin.config().multiplierStep();
        double value;
        if (step > 0) {
            int steps = (int) Math.floor((max - min) / step + 1e-9);
            value = min + step * ThreadLocalRandom.current().nextInt(steps + 1);
        } else {
            value = ThreadLocalRandom.current().nextDouble(min, max);
        }
        return Math.round(Math.min(max, value) * 10000.0) / 10000.0;
    }

    private List<Component> buildLore(Mineral mineral, double multiplier) {
        LangManager lang = plugin.lang();
        List<Component> lore = new ArrayList<>();
        Rarity rarity = mineral.rarity();

        lore.add(plain(lang.component("mineral-lore-rarity",
                "rarity", rarityName(rarity), "color", rarity.color().asHexString())));
        lore.add(plain(lang.component("mineral-lore-multiplier", "multiplier", formatNumber(multiplier))));
        lore.add(plain(lang.component("mineral-lore-origin", "dimension",
                mineral.dimensions().stream().map(this::dimensionName).collect(Collectors.joining(", ")))));
        if (!mineral.compatibleItems().isEmpty()) {
            lore.add(plain(lang.component("mineral-lore-compat", "items",
                    mineral.compatibleItems().stream().map(this::categoryName).collect(Collectors.joining(", ")))));
        }
        if (!mineral.description().isBlank()) {
            lore.add(Component.empty());
            lore.add(Component.text(mineral.description(), NamedTextColor.DARK_GRAY)
                    .decoration(TextDecoration.ITALIC, false));
        }
        return lore;
    }

    private static Component plain(Component component) {
        return component.decoration(TextDecoration.ITALIC, false);
    }

    // ---- lectura (la usarán el crisol y los yacimientos en fases posteriores) ----

    public String readId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }

    public Double readMultiplier(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(multiplierKey, PersistentDataType.DOUBLE);
    }

    public boolean isMineral(ItemStack item) {
        return readId(item) != null;
    }

    // ---- textos ----

    public String rarityName(Rarity rarity) {
        return plugin.lang().raw("rarity-" + rarity.id());
    }

    public String dimensionName(Dimension dimension) {
        return plugin.lang().raw("dimension-" + dimension.id());
    }

    public String categoryName(ItemCategory category) {
        return plugin.lang().raw("category-" + category.id());
    }

    /** "0.35" para fijos, "7.5-9.5" para rangos. */
    public static String multiplierText(Mineral mineral) {
        return mineral.isFixedMultiplier()
                ? formatNumber(mineral.multiplierMin())
                : formatNumber(mineral.multiplierMin()) + "-" + formatNumber(mineral.multiplierMax());
    }

    /** Hasta 2 decimales, sin ceros sobrantes (2.0 -> "2", 2.50 -> "2.5"). */
    public static String formatNumber(double value) {
        BigDecimal decimal = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        return decimal.toPlainString();
    }
}
