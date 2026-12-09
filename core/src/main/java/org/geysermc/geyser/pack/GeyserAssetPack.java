/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.pack;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.GeyserLogger;
import org.geysermc.geyser.configuration.GeyserConfigDirectory;
import org.geysermc.geyser.registry.loader.ResourcePackLoader;
import org.geysermc.geyser.text.GeyserLocale;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.ProviderNotFoundException;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

public sealed interface GeyserAssetPack {
    String EXTENSION = ".geyserpack";
    String MANIFEST_PATH = "geyser_manifest.json";

    String name();

    Path source();

    void enumerate(ContentType type, Consumer<Path> consumer);

    TextColor color();

    Component createTooltip(String locale);

    default Component createComponent(String locale) {
        Component tooltip = Component.empty().append(Component.text(name()).color(color())).append(createTooltip(locale));

        return Component.text("[" + name() + "]")
            .style(style -> style.color(color()).hoverEvent(tooltip));
    }

    static List<GeyserAssetPack> load(GeyserImpl geyser) {
        return load(geyser.configDir(), geyser.getLogger());
    }

    static List<GeyserAssetPack> load(GeyserConfigDirectory configDir, GeyserLogger logger) {
        Path cache = configDir.createIfAbsent(GeyserConfigDirectory.CACHE_GEYSER_PACKS);
        Path packsDirectory = configDir.createIfAbsent(GeyserConfigDirectory.PACKS);

        // This used to be a nice one stream statement, but we had to split it up to log stuff :(
        // Maybe it'll be possible with Java 25's Gatherer system

        Set<Pending> pendingPacks = new ObjectLinkedOpenHashSet<>();
        try (Stream<Path> packs = Files.list(packsDirectory)) {
            packs.filter(GeyserAssetPack::isGeyserAssetPack) // Iterate over all files in the packs directory, filtering for Geyser packs
                .map(pack -> tryLoad(pack, logger)) // Try to load all Geyser packs - read their manifest to get their UUID and version
                .sorted(Pending.COMPARATOR) // Sort the packs by version - highest version first, then compare by path
                .forEach(pack -> {
                    if (!pendingPacks.add(pack)) { // Drop packs with equal UUID, stream is sorted so highest version always wins
                        logger.warning("Ignoring Geyser pack " + pack.source() + " as another pack with a higher version is present!");
                        pendingPacks.add(new Failed(FailureReason.HIGHER_VERSION_PRESENT, pack.source()));
                    }
                });
        } catch (IOException exception) {
            logger.error("Failed to list packs directory when reading Geyser packs!" ,exception);
            return List.of();
        }

        return pendingPacks.stream()
            .map(pending -> pending.open(cache, logger)) // Now extract the remaining packs into the cache folder
            .toList(); // Profit
    }

    private static Failed fail(FailureReason reason, Path source) {
        return new Failed(reason, source);
    }

    enum ContentType {
        PACKS,
        MAPPINGS,
        LOCALES
    }

    enum FailureReason {
        INVALID_ZIP("invalid_zip"),
        MISSING_MANIFEST("missing_manifest"),
        MALFORMED_MANIFEST("malformed_manifest"),
        HIGHER_VERSION_PRESENT("higher_version_present"),
        GENERIC_IO("generic_io");

        private final String translation;

        FailureReason(String translation) {
            this.translation = "geyser.commands.packs.failed." + translation;
        }
    }

    record Success(GeyserManifest manifest, Path root, Path source) implements GeyserAssetPack {
        private static final String JSON_GLOB = "**.json";

        @Override
        public String name() {
            return manifest.metadata().name().orElseGet(() -> source.getFileName().toString());
        }

        @Override
        public void enumerate(ContentType type, Consumer<Path> consumer) {
            switch (type) {
                case PACKS -> listDirectory("packs", ResourcePackLoader.PACK_GLOB, consumer);
                case MAPPINGS -> listDirectory("mappings", JSON_GLOB, consumer);
                case LOCALES -> listDirectory("locales", JSON_GLOB, consumer);
            }
        }

        @Override
        public TextColor color() {
            return NamedTextColor.GREEN;
        }

        @Override
        public Component createTooltip(String locale) {
            return manifest.metadata().createTooltip(source, locale);
        }

        private void listDirectory(String directory, String glob, Consumer<Path> consumer) {
            Path path = root.resolve(directory);
            if (!Files.isDirectory(path)) {
                return;
            }

            try (DirectoryStream<Path> files = Files.newDirectoryStream(path, glob)) {
                files.forEach(consumer);
            } catch (IOException exception) {
                GeyserImpl.getInstance().getLogger().error("Failed to read files in " + path + "!", exception);
            }
        }
    }

    record Failed(FailureReason reason, Path source) implements GeyserAssetPack, Pending {

        @Override
        public String name() {
            return source.getFileName().toString();
        }

        @Override
        public void enumerate(ContentType type, Consumer<Path> consumer) {
            // noop
        }

        @Override
        public TextColor color() {
            return NamedTextColor.RED;
        }

        @Override
        public Component createTooltip(String locale) {
            return Component.newline()
                .append(Component.text(GeyserLocale.getPlayerLocaleString("geyser.commands.packs.failed", locale))).appendNewline()
                .append(Component.text(GeyserLocale.getPlayerLocaleString(reason.translation, locale)));
        }

        @Override
        public int version() {
            return 0;
        }

        @Override
        public GeyserAssetPack open(Path cache, GeyserLogger logger) {
            return this;
        }
    }

    sealed interface Pending {
        Comparator<Pending> COMPARATOR = Comparator.comparingInt(Pending::version)
            .reversed()
            .thenComparing(Pending::source);

        int version();

        Path source();

        GeyserAssetPack open(Path cache, GeyserLogger logger);

        record Success(GeyserManifest manifest, Path source) implements Pending {

            @Override
            public int version() {
                return manifest.version();
            }

            @Override
            public GeyserAssetPack open(Path cache, GeyserLogger logger) {
                try (FileSystem system = FileSystems.newFileSystem(source)) {
                    Path packRoot = system.getPath("/");
                    Path exportedRoot = cache.resolve(manifest.uuid().toString());
                    Path existingManifest = exportedRoot.resolve(MANIFEST_PATH);

                    // If we already have an extracted copy of the manifest, read it and compare it
                    if (Files.isRegularFile(existingManifest)) {
                        try {
                            GeyserManifest existing = GeyserManifest.tryLoad(existingManifest);
                            if (existing.uuidAndVersionEqual(manifest)) {
                                // If the existing manifest's UUID and version both match ours, assume the entire pack cache is correct

                                logger.debug("Existing manifest for " + source + " is up-to-date, using it");
                                return new GeyserAssetPack.Success(existing, exportedRoot, source);
                            }
                            logger.debug("Existing manifest for " + source + " is outdated, overwriting it");
                        } catch (IOException exception) {
                            logger.debug("Failed parsing existing manifest for " + source + ", overwriting it");
                        }

                        // Manifest didn't match what we expected (pack source was updated, manifest was corrupted, etc.)
                        // Delete the old extracted files before extracting the new ones
                        try (Stream<Path> existingFiles = Files.walk(exportedRoot)) {
                            existingFiles.sorted(Comparator.reverseOrder())
                                .forEach(path -> {
                                    try {
                                        Files.delete(path);
                                    } catch (IOException exception) {
                                        logger.error("Failed to delete existing extracted copy of " + source + ": ", exception);
                                    }
                                });
                        }
                    }

                    Files.createDirectories(exportedRoot);

                    try (Stream<Path> files = Files.walk(packRoot)) {
                        files.filter(Files::isRegularFile).forEach(path -> {
                            try {
                                Path destination = exportedRoot.resolve(packRoot.relativize(path).toString());
                                Files.createDirectories(destination.getParent());
                                Files.copy(path, destination);
                            } catch (IOException exception) {
                                logger.error("Failed to extract " + path + " from " + source + "!", exception);
                            }
                        });
                    }

                    return new GeyserAssetPack.Success(manifest, exportedRoot, source);
                } catch (IOException exception) {
                    logger.error("Failed to extract " + source + "!", exception);
                    return fail(FailureReason.GENERIC_IO, source);
                }
            }

            @Override
            public boolean equals(Object other) {
                return other instanceof Success otherPending && otherPending.manifest.uuid().equals(manifest.uuid());
            }

            @Override
            public int hashCode() {
                return manifest.uuid().hashCode();
            }
        }
    }

    private static Pending tryLoad(Path source, GeyserLogger logger) {
        try (FileSystem system = FileSystems.newFileSystem(source)) {
            Path manifestPath = system.getPath(MANIFEST_PATH);
            if (!Files.isRegularFile(manifestPath)) {
                return fail(FailureReason.MISSING_MANIFEST, source);
            }

            try {
                return new Pending.Success(GeyserManifest.tryLoad(manifestPath), source);
            } catch (IOException exception) {
                logger.error("Failed to load " + MANIFEST_PATH + " in Geyser pack " + source + ": ", exception);
                return fail(FailureReason.MALFORMED_MANIFEST, source);
            }
        } catch (ProviderNotFoundException exception) {
            logger.error("Geyser pack " + source + " is not a valid ZIP file!");
            return fail(FailureReason.INVALID_ZIP, source);
        } catch (IOException exception) {
            logger.error("Failed to load Geyser pack " + source + ": ", exception);
            return fail(FailureReason.GENERIC_IO, source);
        }
    }

    private static boolean isGeyserAssetPack(Path path) {
        return path.toString().endsWith(EXTENSION) && Files.isRegularFile(path);
    }
}
