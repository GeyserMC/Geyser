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

package org.geysermc.geyser.registry;

import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.pack.ResourcePackHolder;
import org.geysermc.geyser.pack.SkullResourcePackManager;
import org.geysermc.geyser.registry.loader.ResourcePackLoader;
import org.geysermc.geyser.registry.populator.BlockRegistryPopulator;
import org.geysermc.geyser.registry.populator.CustomBlockRegistryPopulator;
import org.geysermc.geyser.registry.populator.CustomSkullRegistryPopulator;
import org.geysermc.geyser.registry.populator.ItemRegistryPopulator;
import org.geysermc.geyser.registry.populator.TagRegistryPopulator;
import org.geysermc.geyser.util.EntityUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Captures startup registries or constructs isolated candidates for publication.
 */
final class CustomContentGenerationFactory {
    private static final Map<Long, Path> GENERATION_DIRECTORIES = new ConcurrentHashMap<>();

    private CustomContentGenerationFactory() {
    }

    static Set<Long> trackedGenerationIds() {
        return Collections.unmodifiableSet(Set.copyOf(GENERATION_DIRECTORIES.keySet()));
    }

    static void cleanup(long generationId) {
        Path directory = GENERATION_DIRECTORIES.remove(generationId);
        if (directory == null) return;
        try {
            if (Files.exists(directory)) {
                try (var paths = Files.walk(directory)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(path);
                    }
                }
            }
        } catch (IOException ignored) {
            // Best effort: a pack chunk reader may still hold a file for a moment.
        }
    }

    static CustomContentGeneration capture(long id) {
        return new CustomContentGeneration(
            id,
            BlockRegistries.BLOCKS.get(),
            Registries.ITEMS.get(),
            Registries.TAGS.get(),
            BlockRegistries.CUSTOM_BLOCKS.get(),
            BlockRegistries.CUSTOM_BLOCK_STATE_OVERRIDES.get(),
            BlockRegistries.CUSTOM_BLOCK_ITEM_OVERRIDES.get(),
            BlockRegistries.CUSTOM_SKULLS.get(),
            BlockRegistries.NON_VANILLA_BLOCK_IDS.get(),
            Registries.BEDROCK_ENTITY_DEFINITIONS.get(),
            Registries.BEDROCK_ENTITY_IDENTIFIERS.get(),
            Registries.BEDROCK_ENTITY_PROPERTIES.get(),
            Registries.RESOURCE_PACKS.get()
        );
    }

    static CustomContentGeneration build(long id) {
        GeyserImpl geyser = GeyserImpl.getInstance();
        Path generationDirectory = geyser.getBootstrap().getConfigFolder().resolve("cache")
            .resolve("custom_content_generations").resolve(Long.toString(id));
        Path skullPack = null;
        try {
            CustomContentBuildContext context = new CustomContentBuildContext(id);
            CustomSkullRegistryPopulator.populate(context);
            CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.DEFINITION, context);
            CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.VANILLA_REGISTRATION, context);
            CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.NON_VANILLA_REGISTRATION, context);
            CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.CUSTOM_REGISTRATION, context);
            BlockRegistryPopulator.populateCustomContentMappings(context);
            ItemRegistryPopulator.populate(context);
            TagRegistryPopulator.populate(context);
            EntityUtils.callEntityEvents(context);

            skullPack = SkullResourcePackManager.createResourcePack(context.customSkulls(), context.skullSkinCache(), id);
            Path stagedSkullPack = skullPack;
            Map<UUID, ResourcePackHolder> packs = new ResourcePackLoader().loadCandidate(
                geyser.packDirectory(), generationDirectory.resolve("packs"), stagedSkullPack);
            if (stagedSkullPack != null) {
                // loadCandidate copied the skull pack into the generation snapshot.
                Files.deleteIfExists(stagedSkullPack);
                skullPack = null;
            }
            context.resourcePacks(packs);
            CustomContentGeneration generation = context.build();
            GENERATION_DIRECTORIES.put(id, generationDirectory);
            return generation;
        } catch (IOException | RuntimeException exception) {
            cleanup(generationDirectory, skullPack, exception);
            throw new IllegalStateException("Unable to build custom-content generation " + id, exception);
        }
    }

    private static void cleanup(Path generationDirectory, Path skullPack, Exception failure) {
        try {
            if (Files.exists(generationDirectory)) {
                try (var paths = Files.walk(generationDirectory)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(path);
                    }
                }
            }
            if (skullPack != null) {
                Files.deleteIfExists(skullPack);
            }
        } catch (IOException cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

}
