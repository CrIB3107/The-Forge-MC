package com.theforgemc.command;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.core.LangManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Comando /tf. Las fases siguientes añadirán subcomandos (give, picos, forja...). */
public final class TfCommand implements CommandExecutor, TabCompleter {

    private static final String PERM_ADMIN = "theforgemc.admin";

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
                if (!sender.hasPermission(PERM_ADMIN)) {
                    lang.send(sender, "no-permission");
                    return true;
                }
                plugin.reloadAll();
                lang.send(sender, "reloaded");
            }
            default -> lang.send(sender, "unknown-command");
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        LangManager lang = plugin.lang();
        lang.send(sender, "help-header");
        lang.send(sender, "help-help");
        lang.send(sender, "help-info");
        if (sender.hasPermission(PERM_ADMIN)) {
            lang.send(sender, "help-reload");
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
        lang.send(sender, "info-floodgate", "status", floodgate);
        if (sender instanceof Player player) {
            String client = lang.raw(plugin.floodgate().isBedrock(player) ? "client-bedrock" : "client-java");
            lang.send(sender, "info-client", "client", client);
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> options = new ArrayList<>(List.of("help", "info"));
            if (sender.hasPermission(PERM_ADMIN)) {
                options.add("reload");
            }
            for (String option : options) {
                if (option.startsWith(prefix)) {
                    result.add(option);
                }
            }
        }
        return result;
    }
}
