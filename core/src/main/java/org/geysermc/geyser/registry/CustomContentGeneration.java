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

import java.nio.file.Path;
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
    private final Map<String, Path> skullSkinCache;
    private final Set<Long> packGenerationIds;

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
        this(id, blockMappings, itemMappings, tags, customBlocks, customBlockStateOverrides,
            customBlockItemOverrides, customSkulls, nonVanillaBlockIds, entityDefinitions,
            entityIdentifiers, entityProperties, resourcePacks, Map.of(), Set.of());
    }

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
        Map<UUID, ResourcePackHolder> resourcePacks,
        Map<String, Path> skullSkinCache,
        Set<Long> packGenerationIds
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
        this.skullSkinCache = Map.copyOf(skullSkinCache);
        this.packGenerationIds = Set.copyOf(packGenerationIds);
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

    Int2ObjectMap<BlockMappings> blockMappingsByVersion() {
        return blockMappings;
    }

    Int2ObjectMap<ItemMappings> itemMappingsByVersion() {
        return itemMappings;
    }

    Int2ObjectMap<Object2ObjectMap<int[], String>> tagsByVersion() {
        return tags;
    }

    Int2ObjectMap<CustomBlockState> customBlockStateOverrides() {
        return customBlockStateOverrides;
    }

    Map<String, CustomBlockData> customBlockItemOverrides() {
        return customBlockItemOverrides;
    }

    BitSet nonVanillaBlockIds() {
        return nonVanillaBlockIds;
    }

    Map<String, Path> skullSkinCache() {
        return skullSkinCache;
    }

    /**
     * The generation whose staged snapshot directory holds the resource packs of this generation.
     * Normally this is the generation's own id; a partial refresh that did not rebuild packs reuses
     * the previous generation's snapshot, so its directory must be kept alive while referenced.
     */
    public Set<Long> packGenerationIds() {
        return packGenerationIds;
    }

    /**
     * Whether a client session pinned to {@code other} can switch to this generation in place. This is
     * true when the client-visible startup registries are identical by content: per-version item and
     * block mappings, tags, custom block data, entity identifiers and properties, and resource packs
     * (same UUIDs and versions, i.e. the same pack manifests). New entity definitions or new resource
     * packs are only visible after a reconnect.
     * <p>
     * This checks every supported protocol version; a session only needs the version it connected with,
     * so migration uses {@link #compatibleForSession(CustomContentGeneration, int)} instead.
     */
    public boolean compatibleForMigration(CustomContentGeneration other) {
        if (other == null) return false;
        return sameVersions(blockMappings, other.blockMappings)
            && sameVersions(itemMappings, other.itemMappings)
            && sameVersions(tags, other.tags)
            && samePacks(resourcePacks, other.resourcePacks)
            && entityIdentifiers.equals(other.entityIdentifiers)
            && entityProperties.equals(other.entityProperties);
    }

    /**
     * Whether a client session connected with {@code protocolVersion} and pinned to {@code other} can
     * switch to this generation in place alone (mappings, entities and resource packs unchanged).
     * Only the mappings that apply to that protocol are compared: a change in another protocol's
     * palette does not make this session stale. Entity identifiers, entity properties and resource
     * packs are shared across protocols and compared in full.
     */
    public boolean compatibleForSession(CustomContentGeneration other, int protocolVersion) {
        return contentCompatibleForSession(other, protocolVersion) && resourcePacksMatch(other);
    }

    /**
     * Whether a client session connected with {@code protocolVersion} and pinned to {@code other} can
     * switch its custom content (item/block mappings for that protocol, tags, entity identifiers and
     * properties) to this generation in place. Resource packs are not compared here: when only the
     * resource pack changed, a connected session can be re-offered the new pack without reconnecting.
     */
    public boolean contentCompatibleForSession(CustomContentGeneration other, int protocolVersion) {
        if (other == null) return false;
        return sameVersion(blockMappings, other.blockMappings, protocolVersion)
            && sameVersion(itemMappings, other.itemMappings, protocolVersion)
            && sameVersion(tags, other.tags, protocolVersion)
            && entityIdentifiers.equals(other.entityIdentifiers)
            && entityProperties.equals(other.entityProperties);
    }

    /**
     * Whether this generation carries the same resource packs (UUID and version) as {@code other}.
     * When false, connected sessions can still be moved to this generation if a new pack can be
     * re-offered to them mid-session.
     */
    public boolean resourcePacksMatch(CustomContentGeneration other) {
        return other != null && samePacks(resourcePacks, other.resourcePacks);
    }

    private static <T> boolean sameVersion(Int2ObjectMap<T> first, Int2ObjectMap<T> second, int version) {
        T left = forVersionOrNull(first, version);
        T right = forVersionOrNull(second, version);
        if (left == null || right == null) return left == right;
        // Reused mapping instances are identical; a rebuilt mapping is only safe when it is the same object,
        // because its arrays and lookup caches cannot be compared reliably across builds.
        return left == right;
    }

    private static <T> T forVersionOrNull(Int2ObjectMap<T> mappings, int version) {
        int selectedVersion = Integer.MIN_VALUE;
        T selected = null;
        for (Int2ObjectMap.Entry<T> entry : mappings.int2ObjectEntrySet()) {
            int currentVersion = entry.getIntKey();
            if (currentVersion <= version && currentVersion > selectedVersion) {
                selectedVersion = currentVersion;
                selected = entry.getValue();
            }
        }
        return selected;
    }

    private static <T> boolean sameVersions(Int2ObjectMap<T> first, Int2ObjectMap<T> second) {
        if (first == second) return true;
        if (first.size() != second.size()) return false;
        for (Int2ObjectMap.Entry<T> entry : first.int2ObjectEntrySet()) {
            T other = second.get(entry.getIntKey());
            // Reused mappings from a partial refresh are the same instances; rebuilt mappings are not
            // compared field by field because some of them carry mutable lookup caches.
            if (other == null || entry.getValue() != other) return false;
        }
        return true;
    }

    private static boolean samePacks(Map<UUID, ResourcePackHolder> first, Map<UUID, ResourcePackHolder> second) {
        if (first == second) return true;
        if (first.size() != second.size()) return false;
        for (Map.Entry<UUID, ResourcePackHolder> entry : first.entrySet()) {
            ResourcePackHolder other = second.get(entry.getKey());
            if (other == null) return false;
            if (!entry.getValue().version().equals(other.version())) return false;
        }
        return true;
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
