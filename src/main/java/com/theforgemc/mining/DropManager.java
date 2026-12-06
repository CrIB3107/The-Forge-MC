package com.theforgemc.mining;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.mineral.Mineral;
import com.theforgemc.mineral.MineralItemFactory;
import com.theforgemc.mineral.Rarity;
import com.theforgemc.ore.OreFamily;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tablas de recompensas. El botín de un yacimiento (familia F, rareza R) son los minerales
 * de rareza R que pueden aparecer en F: los que listan la familia en su campo 'ores' o,
 * si no tienen 'ores', todos los de la dimensión de la familia.
 */
public final class DropManager {

    public record Reward(Mineral mineral, int amount, double multiplier) { }

    private final TheForgeMCPlugin plugin;

    public DropManager(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    public List<Mineral> pool(OreFamily family, Rarity rarity) {
        List<Mineral> result = new ArrayList<>();
        for (Mineral mineral : plugin.minerals().all()) {
            if (mineral.rarity() != rarity || !mineral.dimensions().contains(family.dimension())) {
                continue;
            }
            boolean listed = mineral.ores().isEmpty()
                    || mineral.ores().stream().anyMatch(ore -> ore.equalsIgnoreCase(family.id()));
            if (listed) {
                result.add(mineral);
            }
        }
        return result;
    }

    public boolean hasPool(OreFamily family, Rarity rarity) {
        return !pool(family, rarity).isEmpty();
    }

    /** Resuelve el botín de un yacimiento. Devuelve null si no hay minerales configurados para él. */
    public Reward roll(OreFamily family, Rarity rarity) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Mineral> pool = pool(family, rarity);

        // Pequeña probabilidad de obtener un mineral de la rareza superior
        Rarity[] all = Rarity.values();
        if (rarity.ordinal() + 1 < all.length && random.nextDouble() < plugin.config().settings().upgradeChance) {
            List<Mineral> upgraded = pool(family, all[rarity.ordinal() + 1]);
            if (!upgraded.isEmpty()) {
                pool = upgraded;
            }
        }
        if (pool.isEmpty()) {
            return null;
        }

        double total = 0;
        for (Mineral mineral : pool) {
            total += mineral.dropWeight();
        }
        double roll = random.nextDouble() * total;
        Mineral chosen = pool.get(pool.size() - 1);
        for (Mineral mineral : pool) {
            roll -= mineral.dropWeight();
            if (roll < 0) {
                chosen = mineral;
                break;
            }
        }
        int amount = random.nextInt(chosen.amountMin(), chosen.amountMax() + 1);
        return new Reward(chosen, amount, plugin.mineralItems().roll(chosen));
    }

    /** Entrega la recompensa al inventario; lo que no quepa cae a los pies del jugador. */
    public void give(Player player, Reward reward) {
        MineralItemFactory factory = plugin.mineralItems();
        int maxStack = Math.max(1, reward.mineral().material().getMaxStackSize());
        int remaining = reward.amount();
        while (remaining > 0) {
            int size = Math.min(remaining, maxStack);
            ItemStack stack = factory.create(reward.mineral(), size, reward.multiplier());
            for (ItemStack leftover : player.getInventory().addItem(stack).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= size;
        }
        player.sendActionBar(plugin.lang().component("mining-reward",
                "amount", String.valueOf(reward.amount()),
                "color", reward.mineral().color().asHexString(),
                "mineral", reward.mineral().displayName()));
    }
}
