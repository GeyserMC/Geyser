/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.registry.mappings;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.item.exception.InvalidCustomMappingsFileException;
import org.geysermc.geyser.registry.mappings.util.MappingsUtil;
import org.geysermc.geyser.registry.mappings.util.NodeReader;
import org.jetbrains.annotations.VisibleForTesting;

import java.io.FileReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

public final class MappingsConfigReader {
    public static final String OPTIONS_KEY = "options";

    private MappingsConfigReader() {}

    public static <K, V> void loadCustomMappingsFromJson(MappingsType<K, V> type, BiConsumer<K, V> consumer) {
        getCustomMappingsDirectoryAndEnsureItExists().ifPresent(customMappingsDirectory -> {
            Path[] mappingsFiles = getCustomMappingsFiles(customMappingsDirectory);
            for (Path mappingsFile : mappingsFiles) {
                readCustomMappings(type, mappingsFile, consumer);
            }
        });
    }

    public static Optional<Path> getCustomMappingsDirectoryAndEnsureItExists() {
        Path customMappingsDirectory = GeyserImpl.getInstance().getBootstrap().getConfigFolder().resolve("custom_mappings");
        if (!ensureMappingsDirectory(customMappingsDirectory)) {
            return Optional.empty();
        }
        return Optional.of(customMappingsDirectory);
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private static boolean ensureMappingsDirectory(Path mappingsDirectory) {
        if (!Files.exists(mappingsDirectory)) {
            try {
                Files.createDirectories(mappingsDirectory);
                return true;
            } catch (IOException exception) {
                GeyserImpl.getInstance().getLogger().error("Failed to create mappings directory", exception);
                return false;
            }
        }
        return true;
    }

    private static Path[] getCustomMappingsFiles(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths
                .filter(child -> child.toString().endsWith(".json"))
                .sorted() // Keep order-dependent conflict resolution deterministic
                .toArray(Path[]::new);
        } catch (IOException exception) {
            GeyserImpl.getInstance().getLogger().error("Failed to gather custom mappings files in directory " + directory, exception);
            return new Path[0];
        }
    }

    @VisibleForTesting
    public static <K, V> void readCustomMappings(MappingsType<K,V> type, Path file, BiConsumer<K, V> consumer) {
        JsonObject mappingsRoot = getMappingsRoot(file);
        if (mappingsRoot == null) {
            return;
        }

        JsonElement mappings = mappingsRoot.get(type.name());
        if (mappings == null) {
            return;
        } else if (!mappings.isJsonObject()) {
            GeyserImpl.getInstance().getLogger().error("Mappings file " + file + " has an invalid " + type.name() + " mappings definition");
            return;
        }

        // getMappingsRoot makes sure format_version exists
        int formatVersion;
        try {
            formatVersion = mappingsRoot.get("format_version").getAsInt();
        } catch (RuntimeException e) {
            GeyserImpl.getInstance().getLogger().error("Mappings file " + file + " has an invalid format version (" + mappingsRoot.get("format_version") + ")");
            return;
        }
        MappingsReader<K, V> reader = type.readers().getOrDefault(formatVersion, null);
        if (reader == null) {
            GeyserImpl.getInstance().getLogger().error("Mappings file " + file + " has an unsupported format version (" + formatVersion + ") for " + type.name() + " mappings");
            return;
        }

        UUID packUuid;
        try {
            packUuid = getPackUuid(mappingsRoot);
        } catch (InvalidCustomMappingsFileException exception) {
            GeyserImpl.getInstance().getLogger().error("Error reading " + OPTIONS_KEY + " in mappings file: " + file + ", skipping it!", exception);
            return;
        }

        reader.read(new MappingsReader.Context<>(mappings.getAsJsonObject(), packUuid, consumer,
            (error, cause) -> {
                String message = "Error occurred whilst reading mappings in " + file + ": " + error;
                if (cause == null) {
                    GeyserImpl.getInstance().getLogger().error(message);
                } else {
                    GeyserImpl.getInstance().getLogger().error(message, cause);
                }
            }));
    }

    private static @Nullable JsonObject getMappingsRoot(Path file) {
        JsonElement root;
        try (FileReader reader = new FileReader(file.toFile())) {
            root = new JsonParser().parse(reader);
        } catch (IOException | JsonParseException e) {
            GeyserImpl.getInstance().getLogger().error("Failed to read custom mapping file: " + file, e);
            return null;
        }

        if (!root.isJsonObject()) {
            GeyserImpl.getInstance().getLogger().error("Mappings file " + file + " is not a JSON object!");
            return null;
        }

        JsonObject mappingsRoot = root.getAsJsonObject();
        if (!mappingsRoot.has("format_version")) {
            GeyserImpl.getInstance().getLogger().error("Mappings file " + file + " is missing the format version field!");
            return null;
        }

        return mappingsRoot;
    }

    private static @Nullable UUID getPackUuid(JsonObject root) throws InvalidCustomMappingsFileException {
        JsonElement options = root.get(OPTIONS_KEY);
        if (options == null) {
            return null;
        }

        return MappingsUtil.readOrThrow(options, "pack_uuid", NodeReader.UUID, "mapping options");
    }
}
