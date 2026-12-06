package com.theforgemc.command;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.core.LangManager;
import com.theforgemc.mineral.Mineral;
import com.theforgemc.mineral.MineralItemFactory;
import com.theforgemc.mineral.Rarity;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Comando /tf. Las fases siguientes añadirán subcomandos (picos, forja...). */
public final class TfCommand implements CommandExecutor, TabCompleter {

    private static final String PERM_ADMIN = "theforgemc.admin";
    private static final int MAX_GIVE_AMOUNT = 2304; // 36 slots x 64
    private static final int PAGE_SIZE = 10;

    private final TheForgeMCPlugin plugin;

    public TfCommand(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        LangManager lang = plugin.lang();
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "help" -> sendHelp(sender);
            case "info" -> sendInfo(sender);
            case "reload" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                plugin.reloadAll();
                lang.send(sender, "reloaded");
                lang.send(sender, "reloaded-minerals", "count", String.valueOf(plugin.minerals().count()));
            }
            case "give" -> handleGive(sender, args);
            case "minerals" -> handleMinerals(sender, args);
            default -> lang.send(sender, "unknown-command");
        }
        return true;
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission(PERM_ADMIN)) {
            return true;
        }
        plugin.lang().send(sender, "no-permission");
        return false;
    }

    // ------------------------------------------------------------------ help / info

    private void sendHelp(CommandSender sender) {
        LangManager lang = plugin.lang();
        lang.send(sender, "help-header");
        lang.send(sender, "help-help");
        lang.send(sender, "help-info");
        if (sender.hasPermission(PERM_ADMIN)) {
            lang.send(sender, "help-reload");
            lang.send(sender, "help-give");
            lang.send(sender, "help-minerals");
        }
    }

    private void sendInfo(CommandSender sender) {
        LangManager lang = plugin.lang();
        boolean dbOk = plugin.data().isHealthy();
        String dbStatus = dbOk
                ? lang.raw("status-ok").replace("{schema}", String.valueOf(plugin.data().schemaVersion()))
                : lang.raw("status-error");
        String floodgate = lang.raw(plugin.floodgate().isAvailable() ? "status-detected" : "status-missing");

        lang.send(sender, "info-header");
        lang.send(sender, "info-version", "version", plugin.getPluginMeta().getVersion());
        lang.send(sender, "info-server", "server", Bukkit.getName(), "mc", Bukkit.getMinecraftVersion());
        lang.send(sender, "info-database", "status", dbStatus);
        lang.send(sender, "info-minerals", "count", String.valueOf(plugin.minerals().count()));
        lang.send(sender, "info-floodgate", "status", floodgate);
        if (sender instanceof Player player) {
            String client = lang.raw(plugin.floodgate().isBedrock(player) ? "client-bedrock" : "client-java");
            lang.send(sender, "info-client", "client", client);
        }
    }

    // ------------------------------------------------------------------ give

    /** /tf give <jugador> <mineral> [cantidad] [multiplicador] */
    private void handleGive(CommandSender sender, String[] args) {
        LangManager lang = plugin.lang();
        if (!requireAdmin(sender)) {
            return;
        }
        if (args.length < 3) {
            lang.send(sender, "give-usage");
            return;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            lang.send(sender, "player-not-found", "player", args[1]);
            return;
        }

        Mineral mineral = plugin.minerals().get(args[2]);
        if (mineral == null) {
            lang.send(sender, "mineral-not-found", "mineral", args[2]);
            return;
        }

        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                amount = -1;
            }
            if (amount < 1 || amount > MAX_GIVE_AMOUNT) {
                lang.send(sender, "invalid-amount", "max", String.valueOf(MAX_GIVE_AMOUNT));
                return;
            }
        }

        Double fixedMultiplier = null;
        if (args.length >= 5) {
            double value;
            try {
                value = Double.parseDouble(args[4]);
            } catch (NumberFormatException e) {
                lang.send(sender, "invalid-multiplier");
                return;
            }
            double epsilon = 1e-9;
            if (!Double.isFinite(value)) {
                lang.send(sender, "invalid-multiplier");
                return;
            }
            if (value < mineral.multiplierMin() - epsilon || value > mineral.multiplierMax() + epsilon) {
                lang.send(sender, "multiplier-out-of-range",
                        "min", MineralItemFactory.formatNumber(mineral.multiplierMin()),
                        "max", MineralItemFactory.formatNumber(mineral.multiplierMax()));
                return;
            }
            fixedMultiplier = Math.max(mineral.multiplierMin(), Math.min(mineral.multiplierMax(), value));
        }

        MineralItemFactory factory = plugin.mineralItems();
        int maxStack = Math.max(1, mineral.material().getMaxStackSize());
        int remaining = amount;
        while (remaining > 0) {
            int size = Math.min(remaining, maxStack);
            double multiplier = fixedMultiplier != null ? fixedMultiplier : factory.roll(mineral);
            ItemStack stack = factory.create(mineral, size, multiplier);
            for (ItemStack leftover : target.getInventory().addItem(stack).values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), leftover);
            }
            remaining -= size;
        }

        String color = mineral.color().asHexString();
        lang.send(sender, "give-success", "amount", String.valueOf(amount), "color", color,
                "mineral", mineral.displayName(), "player", target.getName());
        if (!target.equals(sender)) {
            lang.send(target, "give-received", "amount", String.valueOf(amount), "color", color,
                    "mineral", mineral.displayName());
        }
    }

    // ------------------------------------------------------------------ minerals

    /** /tf minerals [rareza] [página] */
    private void handleMinerals(CommandSender sender, String[] args) {
        LangManager lang = plugin.lang();
        if (!requireAdmin(sender)) {
            return;
        }

        Rarity filter = null;
        int pageArg = -1;
        if (args.length >= 2) {
            Rarity rarity = Rarity.fromId(args[1]);
            if (rarity != null) {
                filter = rarity;
                pageArg = 2;
            } else {
                pageArg = 1;
            }
        }

        int page = 1;
        if (pageArg > 0 && args.length > pageArg) {
            try {
                page = Integer.parseInt(args[pageArg]);
            } catch (NumberFormatException e) {
                lang.send(sender, "unknown-rarity", "value", args[pageArg]);
                return;
            }
        }

        List<Mineral> list = filter == null ? plugin.minerals().all() : plugin.minerals().byRarity(filter);
        if (list.isEmpty()) {
            lang.send(sender, "minerals-empty");
            return;
        }

        int pages = (list.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        page = Math.max(1, Math.min(page, pages));
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(list.size(), from + PAGE_SIZE);

        MineralItemFactory factory = plugin.mineralItems();
        lang.send(sender, "minerals-header", "count", String.valueOf(list.size()),
                "page", String.valueOf(page), "pages", String.valueOf(pages));
        for (Mineral mineral : list.subList(from, to)) {
            lang.send(sender, "minerals-line",
                    "color", mineral.color().asHexString(),
                    "name", mineral.displayName(),
                    "id", mineral.id(),
                    "rarity", factory.rarityName(mineral.rarity()),
                    "multiplier", MineralItemFactory.multiplierText(mineral));
        }
        if (pages > 1) {
            lang.send(sender, "minerals-footer");
        }
    }

    // ------------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        boolean admin = sender.hasPermission(PERM_ADMIN);

        if (args.length == 1) {
            options.add("help");
            options.add("info");
            if (admin) {
                options.add("reload");
                options.add("give");
                options.add("minerals");
            }
        } else if (admin) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("give")) {
                switch (args.length) {
                    case 2 -> Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
                    case 3 -> options.addAll(plugin.minerals().ids());
                    case 4 -> options.addAll(List.of("1", "16", "64"));
                    case 5 -> {
                        Mineral mineral = plugin.minerals().get(args[2]);
                        if (mineral != null && !mineral.isFixedMultiplier()) {
                            options.add(MineralItemFactory.formatNumber(mineral.multiplierMin()));
                            options.add(MineralItemFactory.formatNumber(mineral.multiplierMax()));
                        }
                    }
                    default -> { }
                }
            } else if (sub.equals("minerals") && args.length == 2) {
                for (Rarity rarity : Rarity.values()) {
                    options.add(rarity.id());
                }
            }
        }

        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }
}
