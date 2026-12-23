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
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMaps;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockState;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.entity.BedrockEntityDefinition;
import org.geysermc.geyser.pack.ResourcePackHolder;
import org.geysermc.geyser.registry.type.BlockMappings;
import org.geysermc.geyser.registry.type.CustomSkull;
import org.geysermc.geyser.registry.type.ItemMappings;

import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * An immutable view of all Bedrock-facing custom content associated with a registry generation.
 * The mappings themselves are fully built before a generation is published.
 */
public final class CustomContentGeneration {
    private final long id;
    private final Int2ObjectMap<BlockMappings> blockMappings;
    private final Int2ObjectMap<ItemMappings> itemMappings;
    private final Int2ObjectMap<Object2ObjectMap<int[], String>> tags;
    private final CustomBlockData[] customBlocks;
    private final Int2ObjectMap<CustomBlockState> customBlockStateOverrides;
    private final Map<String, CustomBlockData> customBlockItemOverrides;
    private final Map<String, CustomSkull> customSkulls;
    private final BitSet nonVanillaBlockIds;
    private final Map<Identifier, BedrockEntityDefinition> entityDefinitions;
    private final NbtMap entityIdentifiers;
    private final Set<NbtMap> entityProperties;
    private final Map<UUID, ResourcePackHolder> resourcePacks;

    public CustomContentGeneration(
        long id,
        Int2ObjectMap<BlockMappings> blockMappings,
        Int2ObjectMap<ItemMappings> itemMappings,
        Int2ObjectMap<Object2ObjectMap<int[], String>> tags,
        CustomBlockData[] customBlocks,
        Int2ObjectMap<CustomBlockState> customBlockStateOverrides,
        Map<String, CustomBlockData> customBlockItemOverrides,
        Map<String, CustomSkull> customSkulls,
        BitSet nonVanillaBlockIds,
        Map<Identifier, BedrockEntityDefinition> entityDefinitions,
        NbtMap entityIdentifiers,
        Set<NbtMap> entityProperties,
        Map<UUID, ResourcePackHolder> resourcePacks
    ) {
        this.id = id;
        this.blockMappings = Int2ObjectMaps.unmodifiable(new Int2ObjectOpenHashMap<>(blockMappings));
        this.itemMappings = Int2ObjectMaps.unmodifiable(new Int2ObjectOpenHashMap<>(itemMappings));
        Int2ObjectMap<Object2ObjectMap<int[], String>> tagSnapshot = new Int2ObjectOpenHashMap<>();
        tags.forEach((version, versionTags) -> tagSnapshot.put(version, Object2ObjectMaps.unmodifiable(versionTags)));
        this.tags = Int2ObjectMaps.unmodifiable(tagSnapshot);
        this.customBlocks = customBlocks.clone();
        this.customBlockStateOverrides = Int2ObjectMaps.unmodifiable(new Int2ObjectOpenHashMap<>(customBlockStateOverrides));
        this.customBlockItemOverrides = Map.copyOf(customBlockItemOverrides);
        this.customSkulls = Map.copyOf(customSkulls);
        this.nonVanillaBlockIds = (BitSet) nonVanillaBlockIds.clone();
        this.entityDefinitions = Map.copyOf(entityDefinitions);
        this.entityIdentifiers = entityIdentifiers;
        this.entityProperties = Set.copyOf(entityProperties);
        this.resourcePacks = Collections.unmodifiableMap(new LinkedHashMap<>(resourcePacks));
    }

    public long id() {
        return id;
    }

    public BlockMappings blockMappings(int protocolVersion) {
        return forVersion(blockMappings, protocolVersion);
    }

    public ItemMappings itemMappings(int protocolVersion) {
        return forVersion(itemMappings, protocolVersion);
    }

    public Object2ObjectMap<int[], String> tags(int protocolVersion) {
        return forVersion(tags, protocolVersion);
    }

    public CustomBlockData[] customBlocks() {
        return customBlocks.clone();
    }

    public CustomBlockState customBlockStateOverride(int javaStateId) {
        return customBlockStateOverrides.get(javaStateId);
    }

    public boolean hasNonVanillaBlock(int javaStateId) {
        return nonVanillaBlockIds.get(javaStateId);
    }

    public CustomBlockData customBlockItemOverride(String javaIdentifier) {
        return customBlockItemOverrides.get(javaIdentifier);
    }

    public CustomSkull customSkull(String skinHash) {
        return customSkulls.get(skinHash);
    }

    public Map<String, CustomSkull> customSkulls() {
        return customSkulls;
    }

    public Map<Identifier, BedrockEntityDefinition> entityDefinitions() {
        return entityDefinitions;
    }

    public boolean hasEntityDefinition(BedrockEntityDefinition definition) {
        return entityDefinitions.get(definition.identifier()) == definition;
    }

    public NbtMap entityIdentifiers() {
        return entityIdentifiers;
    }

    public Set<NbtMap> entityProperties() {
        return entityProperties;
    }

    public Map<UUID, ResourcePackHolder> resourcePacks() {
        return resourcePacks;
    }

    private static <T> T forVersion(Int2ObjectMap<T> mappings, int version) {
        int selectedVersion = Integer.MIN_VALUE;
        T selected = null;
        for (Int2ObjectMap.Entry<T> entry : mappings.int2ObjectEntrySet()) {
            int currentVersion = entry.getIntKey();
            if (currentVersion <= version && currentVersion > selectedVersion) {
                selectedVersion = currentVersion;
                selected = entry.getValue();
            }
        }
        if (selected == null) {
            throw new IllegalArgumentException("No mapping available for version: " + version);
        }
        return selected;
    }
}
