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

package org.geysermc.geyser.translator.protocol.java.level;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.SoundEvent;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.level.block.Blocks;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockChangeEntry;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockUpdatePacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JavaBlockUpdateTranslatorTest {
    private static final Vector3i BLOCK = Vector3i.from(1, 0, 1);
    private static final Vector3i WATER = Vector3i.from(1, 3, 1);

    @Test
    void mainHandBucketMakesItsSound() {
        assertEquals(List.of(SoundEvent.BUCKET_EMPTY_WATER), sounds(Items.WATER_BUCKET, Items.AIR, Map.of(Hand.MAIN_HAND, BLOCK), update(BLOCK, Blocks.STONE)));
    }

    /**
     * The main hand clicks first and changes nothing. The server answers that click too, with the block as it was.
     */
    @Test
    void offhandBucketMakesItsSoundOnce() {
        assertEquals(List.of(SoundEvent.BUCKET_EMPTY_WATER), sounds(Items.STICK, Items.WATER_BUCKET, Map.of(Hand.MAIN_HAND, BLOCK, Hand.OFF_HAND, BLOCK),
            update(BLOCK, Blocks.STONE), update(BLOCK, Blocks.STONE)));
    }

    /**
     * The main hand clicks the ground through deep water, the bucket in the offhand clicks the water itself.
     */
    @Test
    void offhandBucketMakesItsSoundWhenTheHandsClickDifferentBlocks() {
        assertEquals(List.of(SoundEvent.BUCKET_FILL_WATER), sounds(Items.STICK, Items.BUCKET, Map.of(Hand.MAIN_HAND, BLOCK, Hand.OFF_HAND, WATER),
            update(BLOCK, Blocks.STONE), update(WATER, Blocks.WATER)));
    }

    /**
     * Only the main hand can open a door, but the server answers both clicks.
     */
    @Test
    void doorMakesItsSoundOnce() {
        assertEquals(List.of(SoundEvent.DOOR_OPEN), sounds(Items.AIR, Items.AIR, Map.of(Hand.MAIN_HAND, BLOCK, Hand.OFF_HAND, BLOCK),
            update(BLOCK, Blocks.OAK_DOOR), update(BLOCK, Blocks.OAK_DOOR)));
    }

    /**
     * Java doesn't open a door for a sneaking player with an item in either hand.
     */
    @Test
    void doorIsSilentForASneakingPlayerWithAnItem() {
        assertEquals(List.of(), sounds(true, Items.STICK, Items.AIR, Map.of(Hand.MAIN_HAND, BLOCK, Hand.OFF_HAND, BLOCK),
            update(BLOCK, Blocks.OAK_DOOR), update(BLOCK, Blocks.OAK_DOOR)));
        assertEquals(List.of(), sounds(true, Items.AIR, Items.STICK, Map.of(Hand.MAIN_HAND, BLOCK, Hand.OFF_HAND, BLOCK),
            update(BLOCK, Blocks.OAK_DOOR), update(BLOCK, Blocks.OAK_DOOR)));
        assertEquals(List.of(SoundEvent.DOOR_OPEN), sounds(true, Items.AIR, Items.AIR, Map.of(Hand.MAIN_HAND, BLOCK), update(BLOCK, Blocks.OAK_DOOR)));
    }

    private static List<SoundEvent> sounds(Item mainHand, Item offhand, Map<Hand, Vector3i> clicked, ClientboundBlockUpdatePacket... updates) {
        return sounds(false, mainHand, offhand, clicked, updates);
    }

    /**
     * @return the sounds sent to the client for the given block updates
     */
    private static List<SoundEvent> sounds(boolean sneaking, Item mainHand, Item offhand, Map<Hand, Vector3i> clicked, ClientboundBlockUpdatePacket... updates) {
        List<SoundEvent> sounds = new ArrayList<>();
        mockContext(context -> {
            GeyserBootstrap bootstrap = mock(GeyserBootstrap.class);
            when(bootstrap.getResourceOrThrow(any())).thenCallRealMethod();
            when(bootstrap.getResourceOrNull(any())).thenCallRealMethod();
            when(context.mockOrSpy(GeyserImpl.class).getBootstrap()).thenReturn(bootstrap);
            Registries.SOUND_TRANSLATORS.load();

            GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            when(session.getLastBlockPlacePosition()).thenReturn(null);
            when(session.getPendingInteractions()).thenReturn(new EnumMap<>(clicked));
            when(session.getGameMode()).thenReturn(GameMode.SURVIVAL);
            when(session.isSneaking()).thenReturn(sneaking);
            when(session.isPlacedBucket()).thenReturn(true);
            doAnswer(invocation -> when(session.isPlacedBucket()).thenReturn(invocation.getArgument(0)))
                .when(session).setPlacedBucket(anyBoolean());
            doAnswer(invocation -> when(session.getAnsweredInteractionHand()).thenReturn(invocation.getArgument(0)))
                .when(session).setAnsweredInteractionHand(any());
            doAnswer(invocation -> {
                if (invocation.getArgument(0) instanceof LevelSoundEventPacket packet) {
                    sounds.add(packet.getSound());
                }
                return null;
            }).when(session).sendUpstreamPacket(any());

            PlayerInventory inventory = new PlayerInventory(session);
            when(session.getPlayerInventory()).thenReturn(inventory);
            inventory.setItem(inventory.getOffsetForHotbar(0), GeyserItemStack.of(session, mainHand.javaId(), 1), session);
            inventory.setItem(PlayerInventory.OFFHAND_SLOT, GeyserItemStack.of(session, offhand.javaId(), 1), session);

            for (ClientboundBlockUpdatePacket update : updates) {
                new JavaBlockUpdateTranslator().translate(session, update);
            }
        });
        return sounds;
    }

    private static ClientboundBlockUpdatePacket update(Vector3i position, Block block) {
        return new ClientboundBlockUpdatePacket(new BlockChangeEntry(position, block.defaultBlockState().javaId()));
    }
}
