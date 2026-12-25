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

package org.geysermc.geyser.translator.protocol.bedrock;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.inventory.HandSlot;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.geysermc.geyser.entity.type.ItemFrameEntity;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.level.block.Blocks;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BlockClick;
import org.geysermc.geyser.session.cache.ItemUseHandLoop;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemOnPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BedrockInventoryTransactionTranslatorTest {
    private static final Vector3i BLOCK = Vector3i.from(1, 0, 1);
    private static final Vector3i OTHER_BLOCK = Vector3i.from(2, 0, 1);
    private static final int TOP_FACE = 1;
    private static final int NORTH_FACE = 2;

    /**
     * One press of a 26.70 client: both hands click, and while the button is down the client repeats the main hand's click.
     */
    @Test
    void repeatOfABlockClickIsDroppedForItsOwnHand() {
        assertEquals(List.of(Hand.MAIN_HAND, Hand.OFF_HAND), handsSent(
            blockClick(BLOCK, HandSlot.MAINHAND), blockClick(BLOCK, HandSlot.OFFHAND),
            blockClick(BLOCK, HandSlot.MAINHAND), blockClick(BLOCK, HandSlot.OFFHAND)));
    }

    /**
     * A bucket in the offhand clicks the water that the main hand clicks through.
     */
    @Test
    void repeatIsDroppedWhenTheHandsClickDifferentBlocks() {
        assertEquals(List.of(Hand.MAIN_HAND, Hand.OFF_HAND), handsSent(
            blockClick(BLOCK, HandSlot.MAINHAND), blockClick(OTHER_BLOCK, HandSlot.OFFHAND),
            blockClick(BLOCK, HandSlot.MAINHAND)));
    }

    /**
     * The client repeats the click every 50 ms while the button is down, and Java should get one of them now and then.
     */
    @Test
    void holdingTheButtonClicksAgain() {
        mockContext(() -> {
            GeyserSession session = session();
            session.getLastBlockClicks().put(HandSlot.MAINHAND, new BlockClick(BLOCK, TOP_FACE, System.currentTimeMillis() - 200));
            assertEquals(List.of(Hand.MAIN_HAND), handsSent(session, blockClick(BLOCK, HandSlot.MAINHAND)));

            // A dropped repeat doesn't start the wait again
            BlockClick recent = new BlockClick(BLOCK, TOP_FACE, Long.MAX_VALUE);
            session.getLastBlockClicks().put(HandSlot.MAINHAND, recent);
            assertEquals(List.of(), handsSent(session, blockClick(BLOCK, HandSlot.MAINHAND)));
            assertSame(recent, session.getLastBlockClicks().get(HandSlot.MAINHAND));
        });
    }

    @Test
    void clickOnAnotherFaceIsNoRepeat() {
        InventoryTransactionPacket otherFace = blockClick(BLOCK, HandSlot.MAINHAND);
        otherFace.setBlockFace(NORTH_FACE);
        assertEquals(List.of(Hand.MAIN_HAND, Hand.MAIN_HAND), handsSent(blockClick(BLOCK, HandSlot.MAINHAND), otherFace));
    }

    @Test
    void itemFrameIsClickedWithOneHand() {
        mockContext(() -> {
            GeyserSession session = session();
            itemFrame(session, BLOCK);
            translate(session, blockClick(BLOCK, HandSlot.MAINHAND), blockClick(BLOCK, HandSlot.OFFHAND));
            verify(session, times(1)).sendDownstreamGamePacket(any(ServerboundInteractPacket.class));
        });
    }

    @Test
    void blockPlacedInFrontOfAnItemFrameIsTakenBack() {
        mockContext(() -> {
            GeyserSession session = session();
            when(session.isSneaking()).thenReturn(true);
            itemFrame(session, BLOCK);
            translate(session, blockClick(BLOCK, HandSlot.OFFHAND));
            verify(session).sendUpstreamPacket(argThat((BedrockPacket packet) -> packet instanceof UpdateBlockPacket update
                && update.getBlockPosition().equals(BLOCK.up()) && update.getDataLayer() == 0));
            verify(session.getPlayerInventoryHolder()).updateSlot(PlayerInventory.OFFHAND_SLOT);
        });
    }

    @Test
    void itemFrameInFrontOfAClickedItemFrameStays() {
        mockContext(() -> {
            GeyserSession session = session();
            when(session.isSneaking()).thenReturn(true);
            when(session.getGeyser().getWorldManager().blockAt(any(), any(Vector3i.class))).thenReturn(Blocks.AIR.defaultBlockState());
            itemFrame(session, BLOCK);
            ItemFrameEntity inFront = itemFrame(session, BLOCK.up());
            translate(session, blockClick(BLOCK, HandSlot.MAINHAND));
            verify(inFront).updateBlock(true);
            verify(session, never()).sendUpstreamPacket(any(UpdateBlockPacket.class));
        });
    }

    private static ItemFrameEntity itemFrame(GeyserSession session, Vector3i position) {
        when(session.getBlockMappings().isItemFrame(any())).thenReturn(true);
        when(session.getWorldBorder().isInsideBorderBoundaries(any())).thenReturn(true);
        ItemFrameEntity itemFrame = mock(ItemFrameEntity.class);
        when(itemFrame.position()).thenReturn(Vector3f.ZERO);
        when(itemFrame.bedrockPosition()).thenReturn(Vector3f.ZERO);
        when(itemFrame.interactAt(any())).thenReturn(InteractionResult.PASS);
        when(itemFrame.interact(any())).thenReturn(InteractionResult.SUCCESS);
        when(session.getItemFrameCache().get(position)).thenReturn(itemFrame);
        return itemFrame;
    }

    @Test
    void lettingGoEndsTheItemUse() {
        mockContext(() -> {
            GeyserSession session = session();
            InventoryTransactionPacket release = new InventoryTransactionPacket();
            release.setTransactionType(InventoryTransactionType.ITEM_RELEASE);
            release.setActionType(0);
            new BedrockInventoryTransactionTranslator().translate(session, release);
            verify(session.getPlayerEntity()).stopUsingItem();
        });
    }

    @Test
    void eachHandWaitsForTheUpdateOfTheBlockItClicked() {
        mockContext(() -> {
            GeyserSession session = session();
            translate(session, blockClick(BLOCK, HandSlot.MAINHAND), blockClick(OTHER_BLOCK, HandSlot.OFFHAND));
            assertEquals(Map.of(Hand.MAIN_HAND, BLOCK, Hand.OFF_HAND, OTHER_BLOCK), session.getPendingInteractions());
            // The next press
            translate(session, blockClick(OTHER_BLOCK, HandSlot.MAINHAND));
            assertEquals(Map.of(Hand.MAIN_HAND, OTHER_BLOCK), session.getPendingInteractions());
        });
    }

    @Test
    void clickOnAnotherBlockIsNoRepeat() {
        assertEquals(List.of(Hand.MAIN_HAND, Hand.OFF_HAND, Hand.MAIN_HAND, Hand.OFF_HAND), handsSent(
            blockClick(BLOCK, HandSlot.MAINHAND), blockClick(BLOCK, HandSlot.OFFHAND),
            blockClick(OTHER_BLOCK, HandSlot.MAINHAND), blockClick(OTHER_BLOCK, HandSlot.OFFHAND)));
    }

    @Test
    void rotationTowardsAimsAtTheClickedPoint() {
        Vector3f eye = Vector3f.from(0.3f, 65.62f, -0.8f);
        // Points on the top, side and bottom of blocks around the player
        assertAimsAt(eye, Vector3i.from(2, 63, 3), Vector3f.from(0.25f, 1, 0.75f));
        assertAimsAt(eye, Vector3i.from(-4, 65, 0), Vector3f.from(1, 0.5f, 0.2f));
        assertAimsAt(eye, Vector3i.from(1, 68, -2), Vector3f.from(0.6f, 0, 0.4f));
    }

    private static void assertAimsAt(Vector3f eye, Vector3i block, Vector3f click) {
        Vector2f rotation = BedrockInventoryTransactionTranslator.rotationTowards(eye, block, click.getX(), click.getY(), click.getZ());
        double pitch = Math.toRadians(rotation.getX());
        double yaw = Math.toRadians(rotation.getY());
        // Java's view vector, from Entity#calculateViewVector
        Vector3f direction = Vector3f.from(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vector3f target = block.toFloat().add(click.getX(), click.getY(), click.getZ());
        Vector3f expected = target.sub(eye).normalize();
        assertEquals(expected.getX(), direction.getX(), 0.01);
        assertEquals(expected.getY(), direction.getY(), 0.01);
        assertEquals(expected.getZ(), direction.getZ(), 0.01);
    }

    private static InventoryTransactionPacket blockClick(Vector3i position, HandSlot hand) {
        InventoryTransactionPacket packet = new InventoryTransactionPacket();
        packet.setTransactionType(InventoryTransactionType.ITEM_USE);
        packet.setActionType(0);
        packet.setBlockPosition(position);
        packet.setBlockFace(TOP_FACE);
        packet.setHand(hand);
        packet.setClickPosition(Vector3f.from(0.5f, 1, 0.5f));
        return packet;
    }

    /**
     * @return the hand of each block click that reaches the Java server
     */
    private static List<Hand> handsSent(InventoryTransactionPacket... clicks) {
        List<Hand> hands = new ArrayList<>();
        mockContext(() -> {
            GeyserSession session = session();
            // The first click loads classes, which could take longer than the time in which a click counts as a repeat
            translate(session, blockClick(OTHER_BLOCK, HandSlot.MAINHAND));
            session.getLastBlockClicks().clear();
            hands.addAll(handsSent(session, clicks));
        });
        return hands;
    }

    private static List<Hand> handsSent(GeyserSession session, InventoryTransactionPacket... clicks) {
        List<Hand> hands = new ArrayList<>();
        doAnswer(invocation -> {
            if (invocation.getArgument(0) instanceof ServerboundUseItemOnPacket packet) {
                hands.add(packet.getHand());
            }
            return null;
        }).when(session).sendDownstreamGamePacket(any());

        translate(session, clicks);
        return hands;
    }

    private static void translate(GeyserSession session, InventoryTransactionPacket... clicks) {
        try (var items = mockStatic(ItemTranslator.class)) {
            // Both hands are empty
            items.when(() -> ItemTranslator.getBedrockItemDefinition(any(), any())).thenReturn(ItemData.AIR.getDefinition());
            BedrockInventoryTransactionTranslator translator = new BedrockInventoryTransactionTranslator();
            for (InventoryTransactionPacket click : clicks) {
                translator.translate(session, click);
            }
        }
    }

    private static GeyserSession session() {
        GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        when(session.protocolVersion()).thenReturn(Bedrock_v2259.CODEC.getProtocolVersion());
        ItemUseHandLoop handLoop = new ItemUseHandLoop(session);
        when(session.getItemUseHandLoop()).thenReturn(handLoop);
        when(session.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(session.getFishingHook()).thenReturn(null);
        when(session.getMouseoverEntity()).thenReturn(null);
        PlayerInventory inventory = new PlayerInventory(session);
        when(session.getPlayerInventory()).thenReturn(inventory);
        when(session.getWorldBorder().isInsideBorderBoundaries()).thenReturn(true);
        when(session.getGeyser().getWorldManager().blockAt(any(), any(Vector3i.class))).thenReturn(Blocks.STONE.defaultBlockState());

        SessionPlayerEntity player = mock(SessionPlayerEntity.class);
        when(player.position()).thenReturn(Vector3f.ZERO);
        when(player.getBlockInteractionRange()).thenReturn(4.5);
        when(session.getPlayerEntity()).thenReturn(player);

        Map<HandSlot, BlockClick> lastBlockClicks = new EnumMap<>(HandSlot.class);
        when(session.getLastBlockClicks()).thenReturn(lastBlockClicks);
        Map<Hand, Vector3i> pendingInteractions = new EnumMap<>(Hand.class);
        when(session.getPendingInteractions()).thenReturn(pendingInteractions);
        return session;
    }
}
