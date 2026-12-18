package com.itmecasey.primamateria;

import com.itmecasey.barelycore.api.config.BarelyCoreConfigs;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registers {@code config/primamateria-common.toml} through {@link BarelyCoreConfigs} from {@link Settings#definitions()},
 * migrating an existing 2026.11.1 {@code primamateria.properties} once via {@link LegacyImport} before the TOML is loaded.
 */
public final class PrimaConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("PrimaMateria");
    private static final String FILE = "primamateria-common.toml";

    private PrimaConfig() {
    }

    public static void register(Path configDir, String modVersion) {
        Path legacyFile = configDir.resolve("primamateria.properties");
        Path tomlFile = configDir.resolve(FILE);
        if (Files.notExists(tomlFile) && Files.isRegularFile(legacyFile)) {
            LegacyImport.migrate(legacyFile, tomlFile, new TomlTarget(tomlFile), modVersion, LocalDate.now().toString(), LOGGER::info);
        }

        var builder = BarelyCoreConfigs.builder(Ids.MODID, BarelyCoreConfigs.Side.LOCAL, FILE);
        Map<String, Supplier<?>> values = new LinkedHashMap<>();
        String section = null;
        for (Settings.Def d : Settings.definitions()) {
            int dot = d.key().indexOf('.');
            String sec = d.key().substring(0, dot);
            String name = d.key().substring(dot + 1);
            if (!sec.equals(section)) {
                if (section != null) {
                    builder.pop();
                }
                builder.push(sec);
                section = sec;
            }
            values.put(d.key(), define(builder, d, name));
        }
        if (section != null) {
            builder.pop();
        }
        builder.onChange(() -> values.forEach((key, supplier) -> Settings.apply(key, supplier.get()))).register();
    }

    private static Supplier<?> define(BarelyCoreConfigs.Builder builder, Settings.Def d, String name) {
        builder.translation("primamateria.configuration." + d.key());
        if (d.fallback() instanceof Boolean flag) {
            return builder.comment(d.comment()).define(name, flag.booleanValue());
        }
        if (d.fallback() instanceof Integer whole) {
            return builder.comment(d.comment()).define(name, whole.intValue(), d.min().intValue(), d.max().intValue());
        }
        if (d.fallback() instanceof Double real) {
            return builder.comment(d.comment()).define(name, real.doubleValue(), d.min().doubleValue(), d.max().doubleValue());
        }
        return builder.comment(d.comment() + " One of " + String.join(", ", d.choices()) + ".")
                .define(name, String.valueOf(d.fallback()), raw -> d.choices().contains(raw));
    }

    /** Writes migrated values into a new TOML file before BarelyCore loads it, and re-reads to verify. */
    private record TomlTarget(Path tomlFile) implements LegacyImport.Target {
        @Override
        public boolean write(Map<String, Object> values) {
            Map<String, Map<String, Object>> tables = new LinkedHashMap<>();
            for (Settings.Def d : Settings.definitions()) {
                int dot = d.key().indexOf('.');
                String sec = d.key().substring(0, dot);
                String name = d.key().substring(dot + 1);
                Object value = values.getOrDefault(d.key(), d.fallback());
                tables.computeIfAbsent(sec, k -> new LinkedHashMap<>()).put(name, value);
            }
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Map<String, Object>> table : tables.entrySet()) {
                sb.append('[').append(table.getKey()).append("]\n");
                for (Map.Entry<String, Object> entry : table.getValue().entrySet()) {
                    sb.append(entry.getKey()).append(" = ").append(literal(entry.getValue())).append('\n');
                }
                sb.append('\n');
            }
            try {
                Files.createDirectories(tomlFile.getParent());
                Files.writeString(tomlFile, sb.toString(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                return true;
            } catch (IOException | RuntimeException ex) {
                LOGGER.warn("Could not write the migrated settings: {}", ex.toString());
                return false;
            }
        }

        @Override
        public boolean verify(Map<String, Object> values) {
            try {
                Map<String, String> read = readToml(tomlFile);
                for (Map.Entry<String, Object> e : values.entrySet()) {
                    String got = read.get(e.getKey());
                    boolean same;
                    if (got == null) {
                        same = false;
                    } else if (e.getValue() instanceof Number expected) {
                        try {
                            same = Double.parseDouble(got) == expected.doubleValue();
                        } catch (NumberFormatException nfe) {
                            same = false;
                        }
                    } else {
                        same = String.valueOf(e.getValue()).equals(got);
                    }
                    if (!same) {
                        LOGGER.warn("Migrated setting {} reads back as {} instead of {}", e.getKey(), got, e.getValue());
                        return false;
                    }
                }
                return true;
            } catch (IOException | RuntimeException ex) {
                LOGGER.warn("Could not re-read {}: {}", tomlFile, ex.toString());
                return false;
            }
        }

        private static Map<String, String> readToml(Path file) throws IOException {
            Map<String, String> out = new LinkedHashMap<>();
            String table = "";
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.startsWith("[") && line.endsWith("]")) {
                    table = line.substring(1, line.length() - 1).trim();
                } else if (!line.isEmpty() && !line.startsWith("#")) {
                    int eq = line.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String key = line.substring(0, eq).trim();
                    String value = line.substring(eq + 1).trim();
                    if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                        value = value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
                    }
                    out.put(table.isEmpty() ? key : table + "." + key, value);
                }
            }
            return out;
        }

        private static String literal(Object value) {
            if (value instanceof String s) {
                return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
            }
            return String.valueOf(value);
        }
    }
}
