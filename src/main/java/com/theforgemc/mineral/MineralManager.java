package com.theforgemc.mineral;

import com.theforgemc.TheForgeMCPlugin;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Catálogo de minerales. Lee todos los .yml dentro de plugins/TheForgeMC/minerals/ (incluye subcarpetas).
 * Un mineral con errores se omite con un aviso claro en consola; no impide cargar el resto.
 */
public final class MineralManager {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");

    private final TheForgeMCPlugin plugin;
    private Map<String, Mineral> byId = Map.of();
    private List<Mineral> sorted = List.of();

    public MineralManager(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File dir = new File(plugin.getDataFolder(), "minerals");
        if (!dir.exists()) {
            for (Rarity rarity : Rarity.values()) {
                plugin.saveResource("minerals/" + rarity.id() + ".yml", false);
            }
        }

        List<Path> files;
        try (Stream<Path> stream = Files.walk(dir.toPath())) {
            files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo leer la carpeta de minerales: " + e.getMessage());
            files = List.of();
        }

        Map<String, Mineral> loaded = new LinkedHashMap<>();
        int problems = 0;

        for (Path path : files) {
            String fileName = path.getFileName().toString();
            String base = fileName.substring(0, fileName.length() - 4);
            Rarity fileRarity = Rarity.fromId(base);
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(path.toFile());

            for (String key : yaml.getKeys(false)) {
                ConfigurationSection section = yaml.getConfigurationSection(key);
                if (section == null) {
                    plugin.getLogger().warning("[" + fileName + "] '" + key + "' no es un mineral válido (se ignora).");
                    problems++;
                    continue;
                }
                try {
                    Mineral mineral = parse(key, section, fileRarity);
                    if (loaded.containsKey(mineral.id())) {
                        plugin.getLogger().warning("[" + fileName + "] mineral duplicado '" + mineral.id() + "' (se ignora).");
                        problems++;
                        continue;
                    }
                    loaded.put(mineral.id(), mineral);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("[" + fileName + "] mineral '" + key + "' omitido: " + e.getMessage());
                    problems++;
                }
            }
        }

        List<Mineral> list = new ArrayList<>(loaded.values());
        list.sort(Comparator.comparing(Mineral::rarity)
                .thenComparingDouble(Mineral::multiplierMin)
                .thenComparing(Mineral::id));

        this.byId = Collections.unmodifiableMap(loaded);
        this.sorted = Collections.unmodifiableList(list);

        plugin.getLogger().info("Minerales cargados: " + loaded.size()
                + (problems > 0 ? " (" + problems + " con problemas, revisa los avisos)" : ""));
    }

    private Mineral parse(String key, ConfigurationSection s, Rarity fileRarity) {
        String id = key.toLowerCase(Locale.ROOT);
        if (!ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("id inválido (usa solo a-z, 0-9 y _)");
        }

        String displayName = s.getString("display-name", key);

        // Rareza: explícita, o la del nombre del archivo (common.yml -> COMMON)
        Rarity rarity;
        if (s.contains("rarity")) {
            rarity = Rarity.fromId(s.getString("rarity"));
            if (rarity == null) {
                throw new IllegalArgumentException("rareza inválida '" + s.getString("rarity") + "'");
            }
        } else if (fileRarity != null) {
            rarity = fileRarity;
        } else {
            throw new IllegalArgumentException("falta 'rarity'");
        }

        // Multiplicador: fijo (multiplier) o rango (multiplier-min / multiplier-max)
        double multMin;
        double multMax;
        if (isNumber(s, "multiplier")) {
            multMin = s.getDouble("multiplier");
            multMax = multMin;
        } else if (isNumber(s, "multiplier-min") && isNumber(s, "multiplier-max")) {
            multMin = s.getDouble("multiplier-min");
            multMax = s.getDouble("multiplier-max");
        } else {
            throw new IllegalArgumentException("falta 'multiplier' o 'multiplier-min' + 'multiplier-max'");
        }
        if (multMin < 0 || multMax < multMin) {
            throw new IllegalArgumentException("multiplicador inválido (mínimo >= 0 y máximo >= mínimo)");
        }

        // Dimensiones
        Set<Dimension> dimensions = EnumSet.noneOf(Dimension.class);
        for (String raw : stringList(s, "dimensions", List.of("OVERWORLD"))) {
            Dimension dimension = Dimension.fromId(raw);
            if (dimension == null) {
                throw new IllegalArgumentException("dimensión inválida '" + raw + "' (OVERWORLD, NETHER, END)");
            }
            dimensions.add(dimension);
        }
        if (dimensions.isEmpty()) {
            throw new IllegalArgumentException("'dimensions' no puede estar vacío");
        }

        String region = s.getString("region", "");
        List<String> ores = List.copyOf(stringList(s, "ores", List.of()));

        double dropWeight = s.getDouble("drop-weight", 1.0);
        if (dropWeight <= 0) {
            throw new IllegalArgumentException("'drop-weight' debe ser mayor que 0");
        }

        int amountMin = s.getInt("amount-min", 1);
        int amountMax = s.getInt("amount-max", amountMin);
        if (amountMin < 1 || amountMax < amountMin) {
            throw new IllegalArgumentException("cantidades inválidas (amount-min >= 1 y amount-max >= amount-min)");
        }

        // Compatibilidad con tipos de objeto (por defecto, todos)
        Set<ItemCategory> compatible = EnumSet.noneOf(ItemCategory.class);
        List<String> compatRaw = s.contains("compatible-items")
                ? stringList(s, "compatible-items", List.of())
                : List.of("WEAPON", "ARMOR", "TOOL");
        for (String raw : compatRaw) {
            ItemCategory category = ItemCategory.fromId(raw);
            if (category == null) {
                throw new IllegalArgumentException("tipo de objeto inválido '" + raw + "' (WEAPON, ARMOR, TOOL)");
            }
            compatible.add(category);
        }

        // Rasgos
        List<TraitRef> traits = new ArrayList<>();
        for (Map<?, ?> raw : s.getMapList("traits")) {
            Object traitId = raw.get("id");
            if (traitId == null) {
                throw new IllegalArgumentException("un rasgo no tiene 'id'");
            }
            double activation = number(raw.get("activation-minimum"), 10);
            double full = number(raw.get("full-power"), 30);
            if (activation < 0 || full > 100 || activation > full) {
                throw new IllegalArgumentException("rasgo " + traitId + ": usa 0 <= activation-minimum <= full-power <= 100");
            }
            Map<String, Object> params = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : raw.entrySet()) {
                String paramKey = String.valueOf(entry.getKey());
                if (!paramKey.equals("id") && !paramKey.equals("activation-minimum") && !paramKey.equals("full-power")) {
                    params.put(paramKey, entry.getValue());
                }
            }
            traits.add(new TraitRef(String.valueOf(traitId).toUpperCase(Locale.ROOT), activation, full,
                    Collections.unmodifiableMap(params)));
        }

        // Apariencia
        ConfigurationSection appearance = s.getConfigurationSection("appearance");
        String materialName = appearance != null ? appearance.getString("material") : null;
        if (materialName == null) {
            throw new IllegalArgumentException("falta 'appearance.material'");
        }
        Material material = Material.matchMaterial(materialName);
        if (material == null || !material.isItem() || material.isAir()) {
            throw new IllegalArgumentException("material inválido '" + materialName + "'");
        }
        TextColor color = parseColor(appearance.getString("color"), rarity.color());

        String description = s.getString("description", "");

        return new Mineral(id, displayName, rarity, multMin, multMax,
                Collections.unmodifiableSet(dimensions), region, ores, dropWeight, amountMin, amountMax,
                Collections.unmodifiableSet(compatible), List.copyOf(traits), material, color, description);
    }

    private static boolean isNumber(ConfigurationSection s, String path) {
        return s.isInt(path) || s.isDouble(path) || s.isLong(path);
    }

    private static double number(Object value, double fallback) {
        return value instanceof Number number ? number.doubleValue() : fallback;
    }

    private static List<String> stringList(ConfigurationSection s, String path, List<String> fallback) {
        if (!s.contains(path)) {
            return fallback;
        }
        if (s.isList(path)) {
            return s.getStringList(path);
        }
        if (s.isString(path)) {
            return List.of(s.getString(path));
        }
        return fallback;
    }

    private static TextColor parseColor(String raw, TextColor fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String text = raw.trim();
        if (text.startsWith("#")) {
            TextColor hex = TextColor.fromHexString(text);
            if (hex != null) {
                return hex;
            }
        }
        NamedTextColor named = NamedTextColor.NAMES.value(text.toLowerCase(Locale.ROOT));
        if (named != null) {
            return named;
        }
        throw new IllegalArgumentException("color inválido '" + raw + "' (usa un nombre como DARK_PURPLE o un hex #RRGGBB)");
    }

    // ---- consultas ----

    public Mineral get(String id) {
        return id == null ? null : byId.get(id.toLowerCase(Locale.ROOT));
    }

    public List<Mineral> all() {
        return sorted;
    }

    public List<Mineral> byRarity(Rarity rarity) {
        return sorted.stream().filter(m -> m.rarity() == rarity).toList();
    }

    public List<String> ids() {
        return sorted.stream().map(Mineral::id).toList();
    }

    public int count() {
        return sorted.size();
    }
}
