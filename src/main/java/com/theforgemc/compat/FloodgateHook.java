package com.theforgemc.compat;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Detección de jugadores Bedrock. Usa reflexión para no requerir Floodgate al compilar ni al ejecutar.
 * Si Floodgate no está, recurre a la comprobación del UUID (los UUID de Floodgate empiezan con 64 bits en cero).
 */
public final class FloodgateHook {

    private Object api;
    private Method isFloodgatePlayer;

    public FloodgateHook(JavaPlugin plugin) {
        if (Bukkit.getPluginManager().getPlugin("floodgate") != null) {
            try {
                Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                api = apiClass.getMethod("getInstance").invoke(null);
                isFloodgatePlayer = apiClass.getMethod("isFloodgatePlayer", UUID.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                api = null;
                isFloodgatePlayer = null;
                plugin.getLogger().warning("Floodgate está instalado pero su API no se pudo enlazar: " + e.getMessage());
            }
        }
    }

    /** true si la API de Floodgate está enlazada. */
    public boolean isAvailable() {
        return api != null;
    }

    public boolean isBedrock(Player player) {
        if (api != null) {
            try {
                return (boolean) isFloodgatePlayer.invoke(api, player.getUniqueId());
            } catch (ReflectiveOperationException ignored) {
                // cae al respaldo
            }
        }
        return player.getUniqueId().getMostSignificantBits() == 0L;
    }
}
