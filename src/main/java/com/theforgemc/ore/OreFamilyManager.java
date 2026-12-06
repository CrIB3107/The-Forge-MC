package com.theforgemc.ore;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.mineral.Dimension;
import com.theforgemc.mineral.Rarity;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Carga las familias de roca desde plugins/TheForgeMC/ores/*.yml. */
public final class OreFamilyManager {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");

    /** Bloque con el que se muestra cada rareza si la familia no define otro. Imitan el color de brillo. */
    private static final Map<Rarity, Material> DEFAULT_DISPLAY = new EnumMap<>(Rarity.class);

    static {
        DEFAULT_DISPLAY.put(Rarity.COMMON, Material.RAW_GOLD_BLOCK);        // amarillo
        DEFAULT_DISPLAY.put(Rarity.UNCOMMON, Material.LAPIS_BLOCK);         // azul
        DEFAULT_DISPLAY.put(Rarity.RARE, Material.EMERALD_BLOCK);           // verde
        DEFAULT_DISPLAY.put(Rarity.EPIC, Material.AMETHYST_BLOCK);          // morado
        DEFAULT_DISPLAY.put(Rarity.LEGENDARY, Material.RAW_COPPER_BLOCK);   // naranja
        DEFAULT_DISPLAY.put(Rarity.MYTHIC, Material.REDSTONE_BLOCK);        // rojo
        DEFAULT_DISPLAY.put(Rarity.RELIC, Material.DIAMOND_BLOCK);          // cian
        DEFAULT_DISPLAY.put(Rarity.EXOTIC, Material.PINK_CONCRETE);         // rosa
        DEFAULT_DISPLAY.put(Rarity.DIVINE, Material.QUARTZ_BLOCK);          // blanco
    }

    private final TheForgeMCPlugin plugin;
    private Map<String, OreFamily> families = Map.of();

    public OreFamilyManager(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File dir = new File(plugin.getDataFolder(), "ores");
        if (!dir.exists()) {
            for (String name : List.of("overworld", "nether", "end")) {
                plugin.saveResource("ores/" + name + ".yml", false);
            }
        }

        List<Path> files;
        try (Stream<Path> stream = Files.walk(dir.toPath())) {
            files = stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted().toList();
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo leer la carpeta de yacimientos: " + e.getMessage());
            files = List.of();
        }

        Map<String, OreFamily> loaded = new LinkedHashMap<>();
        int problems = 0;

        for (Path path : files) {
            String fileName = path.getFileName().toString();
            String base = fileName.substring(0, fileName.length() - 4);
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(path.toFile());

            Dimension fileDimension = Dimension.fromId(yaml.getString("dimension"));
            if (fileDimension == null) {
                fileDimension = Dimension.fromId(base);
            }

            ConfigurationSection section = yaml.getConfigurationSection("families");
            if (section == null) {
                continue; // archivo sin familias todavía (nether.yml / end.yml por defecto)
            }
            for (String key : section.getKeys(false)) {
                ConfigurationSection s = section.getConfigurationSection(key);
                if (s == null) {
                    plugin.getLogger().warning("[" + fileName + "] '" + key + "' no es una familia válida (se ignora).");
                    problems++;
                    continue;
                }
                try {
                    OreFamily family = parse(key, s, fileDimension);
                    if (loaded.containsKey(family.id())) {
                        plugin.getLogger().warning("[" + fileName + "] familia duplicada '" + family.id() + "' (se ignora).");
                        problems++;
                        continue;
                    }
                    loaded.put(family.id(), family);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("[" + fileName + "] familia '" + key + "' omitida: " + e.getMessage());
                    problems++;
                }
            }
        }

        this.families = Collections.unmodifiableMap(loaded);
        plugin.getLogger().info("Familias de roca cargadas: " + loaded.size()
                + (problems > 0 ? " (" + problems + " con problemas, revisa los avisos)" : ""));
    }

    private OreFamily parse(String key, ConfigurationSection s, Dimension fileDimension) {
        String id = key.toLowerCase(Locale.ROOT);
        if (!ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("id inválido (usa solo a-z, 0-9 y _)");
        }

        Dimension dimension = s.contains("dimension") ? Dimension.fromId(s.getString("dimension")) : fileDimension;
        if (dimension == null) {
            throw new IllegalArgumentException("falta una 'dimension' válida (OVERWORLD, NETHER, END)");
        }

        int level = s.getInt("required-pickaxe-level", 1);
        if (level < 1) {
            throw new IllegalArgumentException("'required-pickaxe-level' debe ser >= 1");
        }
        double baseSeconds = s.getDouble("base-seconds", 3.0);
        if (baseSeconds <= 0) {
            throw new IllegalArgumentException("'base-seconds' debe ser mayor que 0");
        }
        int minY = s.getInt("min-y", -64);
        int maxY = s.getInt("max-y", 320);
        if (maxY < minY) {
            throw new IllegalArgumentException("'max-y' no puede ser menor que 'min-y'");
        }
        double spawnWeight = s.getDouble("spawn-weight", 1.0);
        if (spawnWeight <= 0) {
            throw new IllegalArgumentException("'spawn-weight' debe ser mayor que 0");
        }

        Set<Material> hosts = new HashSet<>();
        for (String raw : s.getStringList("hosts")) {
            Material material = Material.matchMaterial(raw);
            if (material == null || !material.isBlock() || material.isAir()) {
                throw new IllegalArgumentException("bloque anfitrión inválido '" + raw + "'");
            }
            hosts.add(material);
        }
        if (hosts.isEmpty()) {
            throw new IllegalArgumentException("'hosts' no puede estar vacío");
        }

        Map<Rarity, Double> weights = new EnumMap<>(Rarity.class);
        ConfigurationSection rw = s.getConfigurationSection("rarity-weights");
        if (rw != null) {
            for (String rarityKey : rw.getKeys(false)) {
                Rarity rarity = Rarity.fromId(rarityKey);
                if (rarity == null) {
                    throw new IllegalArgumentException("rareza inválida en 'rarity-weights': '" + rarityKey + "'");
                }
                double weight = rw.getDouble(rarityKey);
                if (weight < 0) {
                    throw new IllegalArgumentException("peso negativo para " + rarityKey);
                }
                if (weight > 0) {
                    weights.put(rarity, weight);
                }
            }
        }
        if (weights.isEmpty()) {
            throw new IllegalArgumentException("'rarity-weights' necesita al menos una rareza con peso > 0");
        }

        Map<Rarity, Material> display = new EnumMap<>(DEFAULT_DISPLAY);
        ConfigurationSection db = s.getConfigurationSection("display-blocks");
        if (db != null) {
            for (String rarityKey : db.getKeys(false)) {
                Rarity rarity = Rarity.fromId(rarityKey);
                Material material = Material.matchMaterial(String.valueOf(db.getString(rarityKey)));
                if (rarity == null || material == null || !material.isBlock() || material.isAir()) {
                    throw new IllegalArgumentException("'display-blocks' inválido en '" + rarityKey + "'");
                }
                display.put(rarity, material);
            }
        }

        return new OreFamily(id, s.getString("display-name", key), dimension,
                Collections.unmodifiableSet(hosts), level, baseSeconds, minY, maxY, spawnWeight,
                Collections.unmodifiableMap(weights), Collections.unmodifiableMap(display));
    }

    // ---- consultas ----

    public OreFamily get(String id) {
        return id == null ? null : families.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<OreFamily> all() {
        return families.values();
    }

    public List<String> ids() {
        return new ArrayList<>(families.keySet());
    }

    /** Familias que pueden generarse al romper {@code host} a la altura {@code y} en esa dimensión. */
    public List<OreFamily> matching(Dimension dimension, Material host, int y) {
        List<OreFamily> result = new ArrayList<>();
        for (OreFamily family : families.values()) {
            if (family.dimension() == dimension && family.hosts().contains(host)
                    && y >= family.minY() && y <= family.maxY()) {
                result.add(family);
            }
        }
        return result;
    }

    /** Todos los bloques que alguna familia usa para mostrar yacimientos. */
    public Set<Material> allDisplayMaterials() {
        Set<Material> result = EnumSet.noneOf(Material.class);
        result.addAll(DEFAULT_DISPLAY.values());
        for (OreFamily family : families.values()) {
            result.addAll(family.displayBlocks().values());
        }
        return result;
    }
}
