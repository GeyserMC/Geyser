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
 */

package org.geysermc.geyser.registry;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.codec.v2168.Bedrock_v2168;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.util.CustomContentScope;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.type.BlockMappings;
import org.geysermc.geyser.registry.type.ItemMappings;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomContentManagerTest {

    @Test
    void publishesOnlyAfterSuccessfulBuildAndKeepsPinnedGeneration() {
        CustomContentManager manager = new CustomContentManager(
            CustomContentManagerTest::generation,
            CustomContentManagerTest::generation
        );
        manager.initialize();
        CustomContentGeneration pinnedGeneration = manager.current();

        manager.refresh().join();

        assertNotSame(pinnedGeneration, manager.current());
        assertEquals(1, pinnedGeneration.id());
        assertEquals(2, manager.current().id());
    }

    @Test
    void failedBuildLeavesActiveGenerationUnchanged() {
        CustomContentManager manager = new CustomContentManager(
            CustomContentManagerTest::generation,
            id -> {
                throw new IllegalStateException("candidate failed");
            }
        );
        manager.initialize();
        CustomContentGeneration activeGeneration = manager.current();

        assertThrows(CompletionException.class, () -> manager.refresh().join());
        assertSame(activeGeneration, manager.current());
    }

    @Test
    void serializesConcurrentRefreshRequests() {
        AtomicInteger activeBuilds = new AtomicInteger();
        AtomicInteger maximumBuilds = new AtomicInteger();
        CustomContentManager manager = new CustomContentManager(
            CustomContentManagerTest::generation,
            id -> {
                int concurrent = activeBuilds.incrementAndGet();
                maximumBuilds.accumulateAndGet(concurrent, Math::max);
                try {
                    Thread.sleep(25);
                    return generation(id);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                } finally {
                    activeBuilds.decrementAndGet();
                }
            }
        );
        manager.initialize();

        manager.refresh().thenCombine(manager.refresh(), (first, second) -> null).join();

        assertEquals(1, maximumBuilds.get());
        assertEquals(3, manager.current().id());
    }

    @Test
    void candidateRequiresMappingsCoveringEverySupportedBedrockProtocol() {
        int[] paletteProtocols = {
            Bedrock_v2168.CODEC.getProtocolVersion(),
            Bedrock_v2193.CODEC.getProtocolVersion(),
            Bedrock_v2225.CODEC.getProtocolVersion(),
            Bedrock_v2259.CODEC.getProtocolVersion()
        };
        CustomContentBuildContext context = new CustomContentBuildContext(1);
        for (int protocol : paletteProtocols) {
            context.addBlockMappings(protocol, mock(BlockMappings.class));
            context.addItemMappings(protocol, mock(ItemMappings.class));
            context.addTags(protocol, new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<>());
        }
        context.entityIdentifiers(NbtMap.builder().build());

        CustomContentGeneration generation = context.build();

        for (int protocol : GameProtocol.SUPPORTED_BEDROCK_PROTOCOLS) {
            generation.blockMappings(protocol);
            generation.itemMappings(protocol);
            generation.tags(protocol);
        }
    }

    @Test
    void candidateRejectsMissingSupportedProtocolMappings() {
        CustomContentBuildContext context = new CustomContentBuildContext(1);
        context.addBlockMappings(2259, mock(BlockMappings.class));
        context.addItemMappings(2259, mock(ItemMappings.class));
        context.addTags(2259, new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<>());
        context.entityIdentifiers(NbtMap.builder().build());

        assertThrows(IllegalStateException.class, context::build);
    }

    @Test
    void normalizesScopeDependenciesAndExpandsAll() throws Exception {
        Method normalize = CustomContentGenerationFactory.class.getDeclaredMethod("normalize", Set.class);
        normalize.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.function.Function<Set<CustomContentScope>, Set<CustomContentScope>> call =
            scopes -> {
                try {
                    return (Set<CustomContentScope>) normalize.invoke(null, scopes);
                } catch (Exception failure) {
                    throw new IllegalStateException(failure);
                }
            };

        assertEquals(EnumSet.of(CustomContentScope.RESOURCE_PACKS, CustomContentScope.SKULLS,
                CustomContentScope.BLOCKS, CustomContentScope.ITEMS), call.apply(Set.of(CustomContentScope.SKULLS)));
        assertEquals(EnumSet.of(CustomContentScope.BLOCKS, CustomContentScope.ITEMS),
            call.apply(Set.of(CustomContentScope.BLOCKS)));
        assertEquals(EnumSet.of(CustomContentScope.ENTITIES), call.apply(Set.of(CustomContentScope.ENTITIES)));
        assertEquals(EnumSet.of(CustomContentScope.RESOURCE_PACKS), call.apply(Set.of(CustomContentScope.RESOURCE_PACKS)));
        assertEquals(EnumSet.of(CustomContentScope.RESOURCE_PACKS, CustomContentScope.SKULLS,
                CustomContentScope.BLOCKS, CustomContentScope.ITEMS, CustomContentScope.ENTITIES), call.apply(Set.of()));
        assertEquals(call.apply(Set.of()), call.apply(Set.of(CustomContentScope.ALL)));
    }

    @Test
    void scopedRefreshPassesNormalizedScopesAndPreviousGeneration() {
        AtomicReference<Set<CustomContentScope>> receivedScopes = new AtomicReference<>();
        AtomicReference<CustomContentGeneration> receivedPrevious = new AtomicReference<>();
        AtomicInteger builds = new AtomicInteger();
        CustomContentManager manager = new CustomContentManager(
            CustomContentManagerTest::generation,
            (id, scopes, previous) -> {
                builds.incrementAndGet();
                receivedScopes.set(Set.copyOf(scopes));
                receivedPrevious.set(previous);
                return generation(id);
            }
        );
        manager.initialize();
        CustomContentGeneration pinned = manager.current();

        manager.refresh(Set.of(CustomContentScope.SKULLS)).join();

        assertEquals(1, builds.get());
        assertEquals(EnumSet.of(CustomContentScope.RESOURCE_PACKS, CustomContentScope.SKULLS,
            CustomContentScope.BLOCKS, CustomContentScope.ITEMS), receivedScopes.get());
        assertSame(pinned, receivedPrevious.get());
        assertEquals(2, manager.current().id());
        // Item/block mappings are different instances here, so a session pinned to the old generation is stale.
        assertEquals(pinned.id(), 1);
    }

    @Test
    void entityOnlyGenerationReusesContentAndStaysCompatibleWhenClientContentIsUnchanged() {
        BlockMappings blocks = mock(BlockMappings.class);
        ItemMappings items = mock(ItemMappings.class);
        Int2ObjectOpenHashMap<BlockMappings> blockMap = new Int2ObjectOpenHashMap<>();
        blockMap.put(2259, blocks);
        Int2ObjectOpenHashMap<ItemMappings> itemMap = new Int2ObjectOpenHashMap<>();
        itemMap.put(2259, items);
        NbtMap identifiers = NbtMap.builder().putString("format_version", "1.19.0").build();
        NbtMap properties = NbtMap.builder().putString("type", "minecraft:cow").build();
        CustomContentGeneration previous = new CustomContentGeneration(
            1, blockMap, itemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers, Set.of(properties),
            Map.of(), Map.of(), Set.of(1L));

        // Entity-only rebuild producing the same client-visible entity data, reusing everything else.
        NbtMap rebuiltIdentifiers = identifiers.toBuilder().build();
        CustomContentGeneration sameContent = CustomContentGenerationFactory.assemble(
            2, entityContext(rebuiltIdentifiers, Set.of(properties)), previous,
            Set.of(CustomContentScope.ENTITIES), previous.packGenerationIds());
        assertSame(blocks, sameContent.blockMappings(2259));
        assertSame(items, sameContent.itemMappings(2259));
        assertEquals(previous.resourcePacks(), sameContent.resourcePacks());
        assertEquals(Set.of(1L), sameContent.packGenerationIds(), "pack snapshot directory stays referenced");
        assertTrue(sameContent.compatibleForMigration(previous));

        // Entity-only rebuild that adds a property: client needs the new property registry, so reconnect.
        NbtMap changed = NbtMap.builder().putString("type", "minecraft:cow").putString("new", "1").build();
        CustomContentGeneration changedContent = CustomContentGenerationFactory.assemble(
            3, entityContext(rebuiltIdentifiers, Set.of(changed)), previous,
            Set.of(CustomContentScope.ENTITIES), previous.packGenerationIds());
        assertFalse(changedContent.compatibleForMigration(previous));
    }

    private static CustomContentBuildContext entityContext(NbtMap identifiers, Set<NbtMap> properties) {
        CustomContentBuildContext context = new CustomContentBuildContext(2);
        context.entityIdentifiers(identifiers);
        context.entityDefinitions(Map.of());
        context.addEntityProperties(properties);
        context.entityProperties(properties);
        return context;
    }

    @Test
    void compatibilityOnlyChecksTheSessionsOwnProtocol() {
        BlockMappings oldBlocks = mock(BlockMappings.class), newBlocks = mock(BlockMappings.class);
        ItemMappings oldItems = mock(ItemMappings.class), newItems = mock(ItemMappings.class);
        Int2ObjectOpenHashMap<BlockMappings> oldBlockMap = new Int2ObjectOpenHashMap<>();
        oldBlockMap.put(2168, oldBlocks);
        oldBlockMap.put(2259, oldBlocks);
        Int2ObjectOpenHashMap<BlockMappings> newBlockMap = new Int2ObjectOpenHashMap<>();
        newBlockMap.put(2168, newBlocks);
        newBlockMap.put(2259, oldBlocks);
        Int2ObjectOpenHashMap<ItemMappings> oldItemMap = new Int2ObjectOpenHashMap<>();
        oldItemMap.put(2168, oldItems);
        oldItemMap.put(2259, oldItems);
        Int2ObjectOpenHashMap<ItemMappings> newItemMap = new Int2ObjectOpenHashMap<>();
        newItemMap.put(2168, newItems);
        newItemMap.put(2259, oldItems);
        NbtMap identifiers = NbtMap.builder().putString("format_version", "1.19.0").build();
        NbtMap properties = NbtMap.builder().putString("type", "minecraft:cow").build();
        CustomContentGeneration old = new CustomContentGeneration(
            1, oldBlockMap, oldItemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers, Set.of(properties), Map.of(), Map.of(), Set.of(1L));
        CustomContentGeneration next = new CustomContentGeneration(
            2, newBlockMap, newItemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers.toBuilder().build(), Set.of(properties), Map.of(), Map.of(), Set.of(1L));

        assertFalse(next.compatibleForSession(old, 2168), "2168 has new mappings");
        assertTrue(next.compatibleForSession(old, 2259), "2259 still uses the same mapping instances");
        assertTrue(next.compatibleForSession(old, 2259), "tags are empty in both generations");
        assertFalse(next.compatibleForMigration(old), "the full check sees the changed 2168 mappings");
    }

    @Test
    void migratesASessionOnItsEventLoopWithTheNewMappingsAndGeneration() {
        BlockMappings blocks = mock(BlockMappings.class);
        ItemMappings items = mock(ItemMappings.class);
        Int2ObjectOpenHashMap<BlockMappings> blockMap = new Int2ObjectOpenHashMap<>();
        blockMap.put(2259, blocks);
        Int2ObjectOpenHashMap<ItemMappings> itemMap = new Int2ObjectOpenHashMap<>();
        itemMap.put(2259, items);
        NbtMap identifiers = NbtMap.builder().putString("format_version", "1.19.0").build();
        NbtMap properties = NbtMap.builder().putString("type", "minecraft:cow").build();
        CustomContentGeneration old = new CustomContentGeneration(
            1, blockMap, itemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers, Set.of(properties), Map.of(), Map.of(), Set.of(1L));
        CustomContentGeneration next = new CustomContentGeneration(
            2, blockMap, itemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers.toBuilder().build(), Set.of(properties), Map.of(), Map.of(), Set.of(1L));

        GeyserSession session = mock(GeyserSession.class);
        org.geysermc.geyser.session.UpstreamSession upstream = mock(org.geysermc.geyser.session.UpstreamSession.class);
        when(session.getContentGeneration()).thenReturn(old);
        when(session.getUpstream()).thenReturn(upstream);
        when(upstream.getProtocolVersion()).thenReturn(2259);
        AtomicReference<Runnable> scheduled = new AtomicReference<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            scheduled.set(invocation.getArgument(0));
            return null;
        }).when(session).executeInEventLoop(org.mockito.ArgumentMatchers.any(Runnable.class));

        CustomContentManager manager = new CustomContentManager(
            CustomContentManagerTest::generation,
            (id, scopes, previous) -> next
        );
        manager.initialize();
        int migrated = manager.migrateSessions(List.of(session), next);

        assertEquals(1, migrated);
        assertTrue(scheduled.get() != null, "migration runs on the session event loop");
        org.mockito.Mockito.verify(session, org.mockito.Mockito.never()).setContentGeneration(next);
        scheduled.get().run();
        org.mockito.Mockito.verify(session).setBlockMappings(blocks);
        org.mockito.Mockito.verify(session).setItemMappings(items);
        org.mockito.Mockito.verify(session).setContentGeneration(next);
        assertEquals(old.id(), 1);
    }

    @Test
    void aResourcePackOnlyRefreshUpdatesThePackOfAConnectedSessionWithoutReconnect() throws Exception {
        BlockMappings blocks = mock(BlockMappings.class);
        ItemMappings items = mock(ItemMappings.class);
        Int2ObjectOpenHashMap<BlockMappings> blockMap = new Int2ObjectOpenHashMap<>();
        blockMap.put(2259, blocks);
        Int2ObjectOpenHashMap<ItemMappings> itemMap = new Int2ObjectOpenHashMap<>();
        itemMap.put(2259, items);
        NbtMap identifiers = NbtMap.builder().putString("format_version", "1.19.0").build();
        NbtMap properties = NbtMap.builder().putString("type", "minecraft:cow").build();
        java.util.UUID packId = java.util.UUID.randomUUID();
        org.geysermc.geyser.pack.ResourcePackHolder oldPack = mock(org.geysermc.geyser.pack.ResourcePackHolder.class);
        org.geysermc.geyser.pack.ResourcePackHolder newPack = mock(org.geysermc.geyser.pack.ResourcePackHolder.class);
        when(oldPack.version()).thenReturn(mock(org.geysermc.geyser.api.pack.ResourcePackManifest.Version.class));
        when(newPack.version()).thenReturn(mock(org.geysermc.geyser.api.pack.ResourcePackManifest.Version.class));
        CustomContentGeneration old = new CustomContentGeneration(
            1, blockMap, itemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers, Set.of(properties), Map.of(packId, oldPack), Map.of(), Set.of(1L));
        CustomContentGeneration next = new CustomContentGeneration(
            2, blockMap, itemMap, new Int2ObjectOpenHashMap<>(), new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(), Map.of(), Map.of(), new BitSet(),
            Map.of(), identifiers.toBuilder().build(), Set.of(properties), Map.of(packId, newPack), Map.of(), Set.of(2L));

        assertTrue(next.contentCompatibleForSession(old, 2259));
        assertFalse(next.resourcePacksMatch(old));
        assertFalse(next.compatibleForSession(old, 2259));

        GeyserSession session = mock(GeyserSession.class);
        org.geysermc.geyser.session.UpstreamSession upstream = mock(org.geysermc.geyser.session.UpstreamSession.class);
        org.cloudburstmc.protocol.bedrock.BedrockServerSession connection =
                mock(org.cloudburstmc.protocol.bedrock.BedrockServerSession.class);
        org.geysermc.geyser.network.bedrock.UpstreamPacketHandler handler =
                mock(org.geysermc.geyser.network.bedrock.UpstreamPacketHandler.class);
        AtomicReference<CustomContentGeneration> pinned = new AtomicReference<>(old);
        when(session.getContentGeneration()).thenAnswer(invocation -> pinned.get());
        org.mockito.Mockito.doAnswer(invocation -> {
            pinned.set(invocation.getArgument(0));
            return null;
        }).when(session).setContentGeneration(org.mockito.ArgumentMatchers.any(CustomContentGeneration.class));
        when(session.isSpawned()).thenReturn(true);
        when(session.getUpstream()).thenReturn(upstream);
        when(upstream.getProtocolVersion()).thenReturn(2259);
        when(upstream.isInitialized()).thenReturn(true);
        when(upstream.getSession()).thenReturn(connection);
        when(connection.getPacketHandler()).thenReturn(handler);
        AtomicReference<Runnable> scheduled = new AtomicReference<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            scheduled.set(invocation.getArgument(0));
            return null;
        }).when(session).executeInEventLoop(org.mockito.ArgumentMatchers.any(Runnable.class));

        CustomContentManager manager = new CustomContentManager(
            id -> old,
            (id, scopes, previous) -> next
        );
        manager.initialize();
        // Publish the new generation like refresh() does, without needing a live GeyserImpl for the session loop.
        java.lang.reflect.Field activeField = CustomContentManager.class.getDeclaredField("active");
        activeField.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<CustomContentGeneration> active =
                (AtomicReference<CustomContentGeneration>) activeField.get(manager);
        active.set(next);
        assertEquals(1, manager.migrateSessions(List.of(session), next));

        assertTrue(scheduled.get() != null, "migration runs on the session event loop");
        scheduled.get().run();
        org.mockito.Mockito.verify(session).setBlockMappings(blocks);
        org.mockito.Mockito.verify(session).setItemMappings(items);
        org.mockito.Mockito.verify(session).setContentGeneration(next);
        org.mockito.Mockito.verify(handler).updateResourcePacks();
        org.mockito.Mockito.verify(session, org.mockito.Mockito.never())
                .disconnect(org.mockito.ArgumentMatchers.anyString());
        // Simulate the server session manager now reporting the migrated session, so isStale sees the
        // published generation for it (the public isStale path also checks the real session's upstream).
        when(session.getContentGeneration()).thenReturn(next);
        assertFalse(manager.isStale(session), "the migrated session received the new pack without reconnecting");
    }

    private static CustomContentGeneration generation(long id) {
        return new CustomContentGeneration(
            id,
            new Int2ObjectOpenHashMap<BlockMappings>(),
            new Int2ObjectOpenHashMap<ItemMappings>(),
            new Int2ObjectOpenHashMap<>(),
            new CustomBlockData[0],
            new Int2ObjectOpenHashMap<>(),
            Map.of(),
            Map.of(),
            new BitSet(),
            Map.<Identifier, org.geysermc.geyser.entity.BedrockEntityDefinition>of(),
            NbtMap.builder().build(),
            Set.of(),
            Map.of()
        );
    }
}
