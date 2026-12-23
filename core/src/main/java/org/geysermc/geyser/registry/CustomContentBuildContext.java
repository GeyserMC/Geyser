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
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockState;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.entity.BedrockEntityDefinition;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.pack.ResourcePackHolder;
import org.geysermc.geyser.registry.type.BlockMappings;
import org.geysermc.geyser.registry.type.CustomSkull;
import org.geysermc.geyser.registry.type.ItemMappings;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mutable, unpublished catalogs used while constructing a custom-content generation.
 */
public final class CustomContentBuildContext {
    private final long id;
    private final Int2ObjectMap<BlockMappings> blockMappings = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectMap<ItemMappings> itemMappings = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectMap<Object2ObjectMap<int[], String>> tags = new Int2ObjectOpenHashMap<>();
    private final List<CustomBlockData> customBlocks = new ArrayList<>();
    private final Int2ObjectMap<CustomBlockState> customBlockStateOverrides = new Int2ObjectOpenHashMap<>();
    private final Map<String, CustomBlockData> customBlockItemOverrides = new HashMap<>();
    private final Map<String, CustomSkull> customSkulls = new HashMap<>();
    private final Map<String, Path> skullSkinCache = new HashMap<>();
    private final BitSet nonVanillaBlockIds = new BitSet();
    private final Map<Identifier, BedrockEntityDefinition> entityDefinitions = new HashMap<>();
    private final Set<NbtMap> entityProperties = new HashSet<>();
    private final Map<UUID, ResourcePackHolder> resourcePacks = new HashMap<>();
    private NbtMap entityIdentifiers;

    public CustomContentBuildContext(long id) {
        this.id = id;
    }

    public void addBlockMappings(int protocolVersion, BlockMappings mappings) {
        blockMappings.put(protocolVersion, mappings);
    }

    public void addItemMappings(int protocolVersion, ItemMappings mappings) {
        itemMappings.put(protocolVersion, mappings);
    }

    public void addTags(int protocolVersion, Object2ObjectMap<int[], String> versionTags) {
        tags.put(protocolVersion, versionTags);
    }

    void blockMappings(Int2ObjectMap<BlockMappings> mappings) {
        blockMappings.clear();
        blockMappings.putAll(mappings);
    }

    void itemMappings(Int2ObjectMap<ItemMappings> mappings) {
        itemMappings.clear();
        itemMappings.putAll(mappings);
    }

    void tags(Int2ObjectMap<Object2ObjectMap<int[], String>> versionTags) {
        tags.clear();
        tags.putAll(versionTags);
    }

    Int2ObjectMap<BlockMappings> allBlockMappings() {
        return blockMappings;
    }

    Int2ObjectMap<ItemMappings> allItemMappings() {
        return itemMappings;
    }

    Int2ObjectMap<Object2ObjectMap<int[], String>> allTags() {
        return tags;
    }

    Int2ObjectMap<CustomBlockState> allCustomBlockStateOverrides() {
        return customBlockStateOverrides;
    }

    Map<String, CustomBlockData> allCustomBlockItemOverrides() {
        return customBlockItemOverrides;
    }

    BitSet allNonVanillaBlockIds() {
        return nonVanillaBlockIds;
    }

    Map<Identifier, BedrockEntityDefinition> allEntityDefinitions() {
        return entityDefinitions;
    }

    NbtMap allEntityIdentifiers() {
        return entityIdentifiers;
    }

    Set<NbtMap> allEntityProperties() {
        return entityProperties;
    }

    Map<String, Path> allSkullSkinCache() {
        return skullSkinCache;
    }

    Map<UUID, ResourcePackHolder> allResourcePacks() {
        return resourcePacks;
    }

    void skullSkinCache(Map<String, Path> cache) {
        skullSkinCache.clear();
        skullSkinCache.putAll(cache);
    }

    void entityProperties(Set<NbtMap> properties) {
        entityProperties.clear();
        entityProperties.addAll(properties);
    }

    public void customBlocks(List<CustomBlockData> blocks) {
        customBlocks.clear();
        customBlocks.addAll(blocks);
    }

    public List<CustomBlockData> customBlocks() {
        return List.copyOf(customBlocks);
    }

    public Map<String, CustomSkull> customSkulls() {
        return Map.copyOf(customSkulls);
    }

    public Map<String, Path> skullSkinCache() {
        return Map.copyOf(skullSkinCache);
    }

    public void addSkullSkin(String skinHash, Path path) {
        skullSkinCache.put(skinHash, path);
    }

    public CustomBlockData customBlockItemOverride(String javaIdentifier) {
        return customBlockItemOverrides.get(javaIdentifier);
    }

    public CustomBlockState customBlockStateOverride(int javaStateId) {
        return customBlockStateOverrides.get(javaStateId);
    }

    public BlockMappings blockMappings(int protocolVersion) {
        return blockMappings.get(protocolVersion);
    }

    public ItemMappings itemMappings(int protocolVersion) {
        return itemMappings.get(protocolVersion);
    }

    public void nonVanillaBlockIds(BitSet ids) {
        nonVanillaBlockIds.clear();
        nonVanillaBlockIds.or(ids);
    }

    public void customBlockStateOverrides(Int2ObjectMap<CustomBlockState> overrides) {
        customBlockStateOverrides.clear();
        customBlockStateOverrides.putAll(overrides);
    }

    public void customBlockItemOverrides(Map<String, CustomBlockData> overrides) {
        customBlockItemOverrides.clear();
        customBlockItemOverrides.putAll(overrides);
    }

    public void customSkulls(Map<String, CustomSkull> skulls) {
        customSkulls.clear();
        customSkulls.putAll(skulls);
    }

    public void addEntityDefinition(BedrockEntityDefinition definition) {
        entityDefinitions.put(definition.identifier(), definition);
    }

    public Map<Identifier, BedrockEntityDefinition> entityDefinitions() {
        return entityDefinitions;
    }

    public void entityDefinitions(Map<Identifier, BedrockEntityDefinition> definitions) {
        entityDefinitions.clear();
        entityDefinitions.putAll(definitions);
    }

    public void entityIdentifiers(NbtMap identifiers) {
        entityIdentifiers = identifiers;
    }

    public void addEntityProperties(Set<NbtMap> properties) {
        entityProperties.addAll(properties);
    }

    public void resourcePacks(Map<UUID, ResourcePackHolder> packs) {
        resourcePacks.clear();
        resourcePacks.putAll(packs);
    }

    public CustomContentGeneration build() {
        if (entityIdentifiers == null) {
            throw new IllegalStateException("Custom-content generation is missing required registry data");
        }
        for (int protocolVersion : GameProtocol.SUPPORTED_BEDROCK_PROTOCOLS) {
            if (!hasMappingForVersion(blockMappings, protocolVersion)
                || !hasMappingForVersion(itemMappings, protocolVersion)
                || !hasMappingForVersion(tags, protocolVersion)) {
                throw new IllegalStateException("Custom-content generation is missing mappings for Bedrock protocol " + protocolVersion);
            }
        }
        return new CustomContentGeneration(
            id,
            blockMappings,
            itemMappings,
            tags,
            customBlocks.toArray(CustomBlockData[]::new),
            customBlockStateOverrides,
            customBlockItemOverrides,
            customSkulls,
            nonVanillaBlockIds,
            entityDefinitions,
            entityIdentifiers,
            entityProperties,
            resourcePacks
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
}
