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
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.type.BlockMappings;
import org.geysermc.geyser.registry.type.ItemMappings;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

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
