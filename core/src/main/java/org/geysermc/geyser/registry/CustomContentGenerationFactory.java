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

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.util.CustomContentScope;
import org.geysermc.geyser.network.bedrock.GameProtocol;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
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

    /**
     * Expands the requested scopes with their dependencies. An empty set or {@link CustomContentScope#ALL}
     * means everything.
     */
    static EnumSet<CustomContentScope> normalize(Set<CustomContentScope> requested) {
        EnumSet<CustomContentScope> all = EnumSet.allOf(CustomContentScope.class);
        all.remove(CustomContentScope.ALL);
        if (requested == null || requested.isEmpty() || requested.contains(CustomContentScope.ALL)) {
            return all;
        }
        EnumSet<CustomContentScope> scopes = EnumSet.noneOf(CustomContentScope.class);
        for (CustomContentScope scope : requested) {
            if (scope != null && scope != CustomContentScope.ALL) scopes.add(scope);
        }
        if (scopes.isEmpty()) return all;
        if (scopes.contains(CustomContentScope.SKULLS)) {
            scopes.add(CustomContentScope.BLOCKS);
            scopes.add(CustomContentScope.RESOURCE_PACKS);
        }
        if (scopes.contains(CustomContentScope.BLOCKS)) {
            scopes.add(CustomContentScope.ITEMS);
        }
        return scopes;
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
            Registries.RESOURCE_PACKS.get(),
            Map.of(),
            Set.of(id)
        );
    }

    static CustomContentGeneration build(long id) {
        return build(id, EnumSet.allOf(CustomContentScope.class), null);
    }

    /**
     * Builds a candidate generation for the requested scopes, reusing the parts of {@code previous}
     * that were not requested. {@code previous} may be null, in which case everything is built.
     */
    static CustomContentGeneration build(long id, Set<CustomContentScope> requested, CustomContentGeneration previous) {
        if (previous == null) {
            requested = EnumSet.allOf(CustomContentScope.class);
        }
        EnumSet<CustomContentScope> scopes = normalize(requested);

        GeyserImpl geyser = GeyserImpl.getInstance();
        Path generationDirectory = geyser.getBootstrap().getConfigFolder().resolve("cache")
            .resolve("custom_content_generations").resolve(Long.toString(id));
        Path skullPack = null;
        try {
            CustomContentBuildContext context = new CustomContentBuildContext(id);

            if (scopes.contains(CustomContentScope.SKULLS)) {
                CustomSkullRegistryPopulator.populate(context);
            } else if (previous != null) {
                // Skulls are inputs for custom blocks and pack snapshots; reuse the active ones.
                context.customSkulls(previous.customSkulls());
                context.skullSkinCache(previous.skullSkinCache());
            }

            if (scopes.contains(CustomContentScope.BLOCKS)) {
                CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.DEFINITION, context);
                CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.VANILLA_REGISTRATION, context);
                CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.NON_VANILLA_REGISTRATION, context);
                CustomBlockRegistryPopulator.populate(CustomBlockRegistryPopulator.Stage.CUSTOM_REGISTRATION, context);
                BlockRegistryPopulator.populateCustomContentMappings(context);
            } else if (previous != null) {
                context.customBlocks(Arrays.asList(previous.customBlocks()));
                context.customBlockStateOverrides(previous.customBlockStateOverrides());
                context.customBlockItemOverrides(previous.customBlockItemOverrides());
                context.nonVanillaBlockIds(previous.nonVanillaBlockIds());
                context.blockMappings(previous.blockMappingsByVersion());
            }

            if (scopes.contains(CustomContentScope.ITEMS)) {
                ItemRegistryPopulator.populate(context);
                TagRegistryPopulator.populate(context);
            } else if (previous != null) {
                context.itemMappings(previous.itemMappingsByVersion());
                context.tags(previous.tagsByVersion());
            }

            if (scopes.contains(CustomContentScope.ENTITIES)) {
                EntityUtils.callEntityEvents(context);
            } else if (previous != null) {
                context.entityDefinitions(previous.entityDefinitions());
                context.entityIdentifiers(previous.entityIdentifiers());
                context.entityProperties(previous.entityProperties());
            }

            Set<Long> packGenerationIds = Set.of(id);
            if (scopes.contains(CustomContentScope.RESOURCE_PACKS)) {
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
            } else if (previous != null) {
                context.resourcePacks(previous.resourcePacks());
                packGenerationIds = previous.packGenerationIds();
            }

            CustomContentGeneration generation = assemble(id, context, previous, scopes, packGenerationIds);
            if (scopes.contains(CustomContentScope.RESOURCE_PACKS)) {
                GENERATION_DIRECTORIES.put(id, generationDirectory);
            }
            return generation;
        } catch (IOException | RuntimeException exception) {
            cleanup(generationDirectory, skullPack, exception);
            throw new IllegalStateException("Unable to build custom-content generation " + id, exception);
        }
    }

    /**
     * Assembles a generation from the freshly built parts in {@code context} and the previous generation
     * for the scopes that were not rebuilt. Kept separate from {@link #build} so the merge can be
     * unit-tested.
     */
    static CustomContentGeneration assemble(long id, CustomContentBuildContext context,
                                            CustomContentGeneration previous, Set<CustomContentScope> requested,
                                            Set<Long> packGenerationIds) {
        EnumSet<CustomContentScope> scopes = normalize(requested);
        if (!scopes.contains(CustomContentScope.ITEMS) && previous == null) {
            throw new IllegalStateException("Custom-content generation is missing required registry data");
        }
        if (!scopes.contains(CustomContentScope.ENTITIES) && previous == null) {
            throw new IllegalStateException("Custom-content generation is missing required registry data");
        }
        boolean content = scopes.contains(CustomContentScope.ITEMS);
        boolean packs = scopes.contains(CustomContentScope.RESOURCE_PACKS);
        boolean entities = scopes.contains(CustomContentScope.ENTITIES);

        if (content) {
            for (int protocolVersion : GameProtocol.SUPPORTED_BEDROCK_PROTOCOLS) {
                if (!hasMappingForVersion(context.allBlockMappings(), protocolVersion)
                    || !hasMappingForVersion(context.allItemMappings(), protocolVersion)
                    || !hasMappingForVersion(context.allTags(), protocolVersion)) {
                    throw new IllegalStateException("Custom-content generation is missing mappings for Bedrock protocol " + protocolVersion);
                }
            }
        }
        if (entities && context.allEntityIdentifiers() == null) {
            throw new IllegalStateException("Custom-content generation is missing required registry data");
        }

        Int2ObjectMap<org.geysermc.geyser.registry.type.BlockMappings> blockMappings =
            content ? context.allBlockMappings() : previous.blockMappingsByVersion();
        var itemMappings = content ? context.allItemMappings() : previous.itemMappingsByVersion();
        var tags = content ? context.allTags() : previous.tagsByVersion();
        CustomBlockData[] customBlocks = content
            ? context.customBlocks().toArray(CustomBlockData[]::new)
            : previous.customBlocks();
        var stateOverrides = content ? context.allCustomBlockStateOverrides() : previous.customBlockStateOverrides();
        var itemOverrides = content ? context.allCustomBlockItemOverrides() : previous.customBlockItemOverrides();
        var nonVanilla = content ? context.allNonVanillaBlockIds() : previous.nonVanillaBlockIds();
        var skulls = content ? context.customSkulls() : previous.customSkulls();
        var skullCache = content ? context.allSkullSkinCache() : previous.skullSkinCache();
        var definitions = entities ? context.allEntityDefinitions() : previous.entityDefinitions();
        var identifiers = entities ? context.allEntityIdentifiers() : previous.entityIdentifiers();
        var properties = entities ? context.allEntityProperties() : previous.entityProperties();
        var resourcePacks = packs ? context.allResourcePacks() : previous.resourcePacks();
        return new CustomContentGeneration(
            id,
            blockMappings,
            itemMappings,
            tags,
            customBlocks,
            stateOverrides,
            itemOverrides,
            skulls,
            nonVanilla,
            definitions,
            identifiers,
            properties,
            resourcePacks,
            skullCache,
            packGenerationIds
        );
    }

    private static boolean hasMappingForVersion(Int2ObjectMap<?> mappings, int protocolVersion) {
        for (Int2ObjectMap.Entry<?> entry : mappings.int2ObjectEntrySet()) {
            if (entry.getIntKey() <= protocolVersion) {
                return true;
            }
        }
        return false;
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
