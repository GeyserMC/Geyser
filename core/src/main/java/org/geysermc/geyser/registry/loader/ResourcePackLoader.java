/*
 * Copyright (c) 2019-2023 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.registry.loader;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.event.lifecycle.GeyserLoadResourcePacksEvent;
import org.geysermc.geyser.api.pack.PathPackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.ResourcePackManifest;
import org.geysermc.geyser.api.pack.UrlPackCodec;
import org.geysermc.geyser.event.type.GeyserDefineResourcePacksEventImpl;
import org.geysermc.geyser.pack.GeyserResourcePack;
import org.geysermc.geyser.pack.GeyserResourcePackManifest;
import org.geysermc.geyser.pack.ResourcePackHolder;
import org.geysermc.geyser.pack.SkullResourcePackManager;
import org.geysermc.geyser.pack.path.GeyserPathPackCodec;
import org.geysermc.geyser.pack.url.GeyserUrlPackCodec;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.text.GeyserLocale;
import org.geysermc.geyser.util.FileUtils;
import org.geysermc.geyser.util.WebUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads {@link ResourcePack}s within a {@link Path} directory, firing the {@link GeyserDefineResourcePacksEventImpl}.
 */
public class ResourcePackLoader implements RegistryLoader<Path, Map<UUID, ResourcePackHolder>> {

    /**
     * Used to keep track of remote resource packs that the client rejected.
     * If a client rejects such a pack, it falls back to the old method, and Geyser serves a cached variant.
     */
    private static final Cache<String, UrlPackCodec> CACHED_FAILED_PACKS = CacheBuilder.newBuilder()
            .expireAfterWrite(15, TimeUnit.MINUTES)
            .build();

    static final PathMatcher PACK_MATCHER = FileSystems.getDefault().getPathMatcher("glob:**.{zip,mcpack}");

    private static final boolean SHOW_RESOURCE_PACK_LENGTH_WARNING = Boolean.parseBoolean(System.getProperty("Geyser.ShowResourcePackLengthWarning", "true"));

    /**
     * Loop through the packs directory and locate valid resource pack files
     */
    @Override
    public Map<UUID, ResourcePackHolder> load(Path directory) {
        Map<UUID, ResourcePackHolder> packMap = new Object2ObjectOpenHashMap<>();

        if (!Files.exists(directory)) {
            try {
                Files.createDirectory(directory);
            } catch (IOException e) {
                GeyserImpl.getInstance().getLogger().error("Could not create packs directory", e);
            }
        }

        List<Path> resourcePacks;
        try (Stream<Path> stream = Files.list(directory)) {
            resourcePacks = stream.filter(PACK_MATCHER::matches)
                    .collect(Collectors.toCollection(ArrayList::new)); // toList() does not guarantee mutability
        } catch (Exception e) {
            GeyserImpl.getInstance().getLogger().error("Could not list packs directory", e);

            // Ensure the event is fired even if there was an issue reading
            // from our own resource pack directory. External projects may have
            // resource packs located at different locations.
            resourcePacks = new ArrayList<>();
        }

        // Add custom skull pack
        Path skullResourcePack = SkullResourcePackManager.createResourcePack();
        if (skullResourcePack != null) {
            resourcePacks.add(skullResourcePack);
        }

        //noinspection deprecation - we know
        GeyserLoadResourcePacksEvent event = new GeyserLoadResourcePacksEvent(resourcePacks);
        GeyserImpl.getInstance().eventBus().fire(event);

        GeyserDefineResourcePacksEventImpl defineEvent = new GeyserDefineResourcePacksEventImpl(packMap);

        for (Path path : event.resourcePacks()) {
            try {
                defineEvent.register(readPack(path).build());
            } catch (Exception e) {
                GeyserImpl.getInstance().getLogger().error(GeyserLocale.getLocaleStringLog("geyser.resource_pack.broken", path));
                e.printStackTrace();
            }
        }

        // Load all remote resource packs from the config before firing the new event
        loadRemotePacks(defineEvent);
        GeyserImpl.getInstance().eventBus().fire(defineEvent);

        // After loading the new resource packs: let's clean up the old url packs
        cleanupRemotePacks();

        return defineEvent.getPacks();
    }

    /**
     * Builds resource pack holders for a staged custom-content generation. Local packs are copied so
     * changes to the source files cannot alter the packs retained by already-connected sessions.
     */
    public Map<UUID, ResourcePackHolder> loadCandidate(Path directory, Path generationDirectory, @Nullable Path skullResourcePack) throws IOException {
        Files.createDirectories(directory);
        Files.createDirectories(generationDirectory);
        List<Path> resourcePacks;
        try (Stream<Path> stream = Files.list(directory)) {
            resourcePacks = new ArrayList<>(stream.filter(PACK_MATCHER::matches).toList());
        }
        if (skullResourcePack != null) {
            resourcePacks = new ArrayList<>(resourcePacks);
            resourcePacks.add(skullResourcePack);
        }

        GeyserLoadResourcePacksEvent loadEvent = new GeyserLoadResourcePacksEvent(resourcePacks);
        GeyserImpl.getInstance().eventBus().fire(loadEvent);

        Map<UUID, ResourcePackHolder> packs = new Object2ObjectOpenHashMap<>();
        GeyserDefineResourcePacksEventImpl defineEvent = new GeyserDefineResourcePacksEventImpl(packs);
        int index = 0;
        for (Path path : loadEvent.resourcePacks()) {
            Path snapshot = generationDirectory.resolve(index++ + "-" + path.getFileName());
            Files.copy(path, snapshot, StandardCopyOption.REPLACE_EXISTING);
            Path keyPath = path.resolveSibling(path.getFileName() + ".key");
            if (Files.exists(keyPath)) {
                Files.copy(keyPath, snapshot.resolveSibling(snapshot.getFileName() + ".key"), StandardCopyOption.REPLACE_EXISTING);
            }
            defineEvent.register(readPack(snapshot).build());
        }
        for (String url : GeyserImpl.getInstance().config().advanced().resourcePackUrls()) {
            defineEvent.register(new GeyserUrlPackCodec(url).create());
        }
        GeyserImpl.getInstance().eventBus().fire(defineEvent);
        return Map.copyOf(defineEvent.getPacks());
    }

    /**
     * Reads a resource pack builder at the given file. Also searches for a file in the same directory, with the same name
     * but suffixed by ".key", containing the content key. If such file does not exist, no content key is stored.
     *
     * @param path the file to read from, in ZIP format
     * @return a {@link ResourcePack.Builder} representation
     * @throws IllegalArgumentException if the pack manifest was invalid or there was any processing exception
     */
    public static GeyserResourcePack.Builder readPack(Path path) throws IllegalArgumentException {
        if (!PACK_MATCHER.matches(path)) {
            throw new IllegalArgumentException("Resource pack " + path.getFileName() + " must be a .zip or .mcpack file!");
        }

        ResourcePackManifest manifest = readManifest(path, path.getFileName().toString());
        String contentKey;

        try {
            // Check if a file exists with the same name as the resource pack suffixed by .key,
            // and set this as content key. (e.g. test.zip, key file would be test.zip.key)
            Path keyFile = path.resolveSibling(path.getFileName().toString() + ".key");
            contentKey = Files.exists(keyFile) ? Files.readString(keyFile, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            GeyserImpl.getInstance().getLogger().error("Failed to read content key for resource pack " + path.getFileName(), e);
            contentKey = "";
        }

        return new GeyserResourcePack.Builder(new GeyserPathPackCodec(path), manifest, contentKey);
    }

    /**
     * Reads a Resource pack from a URL codec, and returns a resource pack. Unlike {@link ResourcePackLoader#readPack(Path)}
     * this method reads content keys differently.
     *
     * @param codec the URL pack codec with the url to download the pack from
     * @return a {@link GeyserResourcePack} representation
     * @throws IllegalArgumentException if there was an error reading the pack.
     */
    public static GeyserResourcePack.Builder readPack(GeyserUrlPackCodec codec) throws IllegalArgumentException {
        Path path = codec.getFallback().path();
        ResourcePackManifest manifest = readManifest(path, codec.url());
        return new GeyserResourcePack.Builder(codec, manifest);
    }

    private static ResourcePackManifest readManifest(Path path, String packLocation) throws IllegalArgumentException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            Set<String> topLevelFolders = new ObjectOpenHashSet<>();
            boolean backslashes = false;
            for (ZipEntry entry : zip.stream().toList()) {
                String name = entry.getName();
                if (SHOW_RESOURCE_PACK_LENGTH_WARNING && name.length() >= 80) {
                    GeyserImpl.getInstance().getLogger().warning("The resource pack " + packLocation
                            + " has a file in it that meets or exceeds 80 characters in its path (" + name
                            + ", " + name.length() + " characters long). This will cause problems on some Bedrock platforms." +
                            " Please rename it to be shorter, or reduce the amount of folders needed to get to the file.");
                }
                // Some zip tools write \ as the folder separator; Bedrock clients extracting the pack treat it like /
                int backslash = name.indexOf('\\');
                backslashes |= backslash >= 0;
                int slash = name.indexOf('/');
                int separator = slash < 0 || (backslash >= 0 && backslash < slash) ? backslash : slash;
                if (separator >= 0) {
                    topLevelFolders.add(name.substring(0, separator + 1));
                }
            }
            if (backslashes) {
                GeyserImpl.getInstance().getLogger().warning("The resource pack " + packLocation
                        + " uses backslashes (\\) as folder separators. Bedrock clients can fail to load it when it is downloaded"
                        + " from a URL. Please re-zip it with a tool that writes forward slashes (/).");
            }

            // The manifest must be at the root of the pack, or in its only top-level folder
            ZipEntry manifestEntry = findManifest(zip, "");
            if (manifestEntry == null && topLevelFolders.size() == 1) {
                manifestEntry = findManifest(zip, topLevelFolders.iterator().next());
            }
            if (manifestEntry == null) {
                throw new IllegalArgumentException(packLocation + " does not contain a manifest.json or pack_manifest.json "
                        + "at its root, or in its only top-level folder (found folders: " + topLevelFolders + ")");
            }

            try (InputStream stream = zip.getInputStream(manifestEntry)) {
                GeyserResourcePackManifest manifest = FileUtils.loadJson(stream, GeyserResourcePackManifest.class);
                if (manifest == null || manifest.header() == null || manifest.header().uuid() == null) {
                    throw new IllegalArgumentException(manifestEntry.getName() + " in " + packLocation + " has no header uuid");
                }
                return manifest;
            }
        } catch (Exception e) {
            throw new IllegalArgumentException(GeyserLocale.getLocaleStringLog("geyser.resource_pack.broken", packLocation), e);
        }
    }

    private static @Nullable ZipEntry findManifest(ZipFile zip, String folder) {
        ZipEntry entry = zip.getEntry(folder + "manifest.json");
        return entry != null ? entry : zip.getEntry(folder + "pack_manifest.json");
    }

    private void loadRemotePacks(GeyserDefineResourcePacksEventImpl event) {
        GeyserImpl instance = GeyserImpl.getInstance();
        // Unable to make this a static variable, as the test would fail
        final Path cachedDirectory = instance.getBootstrap().getConfigFolder().resolve("cache").resolve("remote_packs");

        if (!Files.exists(cachedDirectory)) {
            try {
                Files.createDirectories(cachedDirectory);
            } catch (IOException e) {
                instance.getLogger().error("Could not create remote pack cache directory", e);
                return;
            }
        }

        List<String> remotePackUrls = instance.config().advanced().resourcePackUrls();
        for (String url : remotePackUrls) {
            try {
                event.register(new GeyserUrlPackCodec(url).create());
            } catch (Throwable e) {
                instance.getLogger().error(GeyserLocale.getLocaleStringLog("geyser.resource_pack.broken", url));
                instance.getLogger().error(e.getMessage());
                if (instance.getLogger().isDebug()) {
                    e.printStackTrace();
                }
            }
        }
    }

    /**
     * Used when a Bedrock client requests a Bedrock resource pack from the server when it should be downloading it
     * from a remote provider. Since this would be called each time a Bedrock client requests a piece of the Bedrock pack,
     * this uses a cache to ensure we aren't re-checking a dozen times.
     *
     * @param codec the codec of the resource pack that wasn't successfully downloaded by a Bedrock client.
     */
    public static void testRemotePack(GeyserSession session, GeyserUrlPackCodec codec, ResourcePackHolder holder) {
        if (CACHED_FAILED_PACKS.getIfPresent(codec.url()) == null) {
            CACHED_FAILED_PACKS.put(codec.url(), codec);
            GeyserImpl.getInstance().getLogger().warning(
                "Bedrock client (%s, playing on %s) was not able to download the resource pack at %s!"
                    .formatted(session.bedrockUsername(), session.getClientData().getDeviceOs().name(), codec.url())
            );

            if (!Registries.RESOURCE_PACKS.get().containsKey(holder.uuid())) {
                GeyserImpl.getInstance().getLogger().warning("Skipping remote resource pack check as pack is not present in global resource pack registry.");
                return;
            }

            codec.testForChanges(holder);
        }
    }

    public static CompletableFuture<@NonNull PathPackCodec> downloadPack(String url, boolean force) throws IllegalArgumentException {
        return CompletableFuture.supplyAsync(() -> {
            Path path;
            try {
                path = WebUtils.downloadRemotePack(url, force);
            } catch (Throwable e) {
                throw new CompletionException(e);
            }

            // Check if the pack is a .zip or .mcpack file
            if (!PACK_MATCHER.matches(path)) {
                throw new IllegalArgumentException("Invalid pack format from url %s! Not a .zip or .mcpack file.".formatted(url));
            }

            // The manifest is checked by readPack, which every caller runs on the downloaded pack
            return new GeyserPathPackCodec(path);
        });
    }

    public static void clear() {
        if (Registries.RESOURCE_PACKS.loaded()) {
            Registries.RESOURCE_PACKS.get().clear();
        }
        CACHED_FAILED_PACKS.invalidateAll();
    }

    public static void cleanupRemotePacks() {
        File cacheFolder = GeyserImpl.getInstance().getBootstrap().getConfigFolder().resolve("cache").resolve("remote_packs").toFile();
        if (!cacheFolder.exists()) {
            return;
        }

        int count = 0;
        final long expireTime = (((long) 1000 * 60 * 60)); // one hour
        for (File cachedPack : Objects.requireNonNull(cacheFolder.listFiles())) {
            if (cachedPack.lastModified() < System.currentTimeMillis() - expireTime) {
                //noinspection ResultOfMethodCallIgnored
                cachedPack.delete();
                count++;
            }
        }

        if (count > 0) {
            GeyserImpl.getInstance().getLogger().debug(String.format("Removed %d cached resource pack files as they are no longer in use!", count));
        }
    }
}
