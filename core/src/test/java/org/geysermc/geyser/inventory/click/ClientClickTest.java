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

package org.geysermc.geyser.inventory.click;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.text.GeyserLocale;
import org.geysermc.geyser.translator.inventory.InventoryTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundSetCreativeModeSlotPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class ClientClickTest {
    private static final int STONE = 1;
    private static final int DIRT = 2;

    @BeforeAll
    static void loadRegistries() {
        mockContext(context -> {
            GeyserBootstrap bootstrap = context.mock(GeyserBootstrap.class);
            when(GeyserImpl.getInstance().getBootstrap()).thenReturn(bootstrap);
            when(bootstrap.getResourceOrThrow(any())).thenAnswer(call -> ClientClickTest.class
                .getClassLoader().getResourceAsStream(call.getArgument(0)));
            Registries.BLOCK_ENTITIES.load();
        });
    }

    @Test
    void leftClickFillsTheStack() {
        run(GameMode.SURVIVAL, player -> {
            player.set(9, STONE, 40);
            player.setCursor(STONE, 40);
            player.click(Click.LEFT, 9);

            player.assertItem(9, STONE, 64);
            player.assertCursor(STONE, 16);
            assertEquals(ContainerActionType.CLICK_ITEM, player.sentClick().getAction());
        });
    }

    @Test
    void shiftClickMovesBetweenMainAndHotbar() {
        run(GameMode.SURVIVAL, player -> {
            player.set(9, STONE, 40);
            player.set(37, STONE, 60);
            player.click(Click.RIGHT_SHIFT, 9);
            player.assertItem(9, 0, 0);
            player.assertItem(37, STONE, 64);
            player.assertItem(36, STONE, 36);

            player.click(Click.LEFT_SHIFT, 36);
            player.assertItem(36, 0, 0);
            player.assertItem(9, STONE, 36);
        });
    }

    @Test
    void doubleClickPrefersPartialStacks() {
        run(GameMode.SURVIVAL, player -> {
            player.setCursor(STONE, 10);
            player.set(9, STONE, 64);
            player.set(10, DIRT, 5);
            player.set(11, STONE, 20);
            player.set(12, STONE, 30);
            player.click(Click.DOUBLE, 13);

            player.assertCursor(STONE, 64);
            player.assertItem(11, 0, 0);
            player.assertItem(12, 0, 0);
            player.assertItem(9, STONE, 60);
            player.assertItem(10, DIRT, 5);
        });
    }

    @Test
    void offhandAndHotbarAreSwapped() {
        run(GameMode.SURVIVAL, player -> {
            player.set(9, STONE, 3);
            player.set(PlayerInventory.OFFHAND_SLOT, DIRT, 4);
            player.click(Click.SWAP_TO_OFFHAND, 9);
            player.assertItem(9, DIRT, 4);
            player.assertItem(PlayerInventory.OFFHAND_SLOT, STONE, 3);

            player.click(Click.swapToHotbar(8), 9);
            player.assertItem(9, 0, 0);
            player.assertItem(44, DIRT, 4);
        });
    }

    @Test
    void middleClickOnlyWorksInCreative() {
        for (GameMode gameMode : List.of(GameMode.SURVIVAL, GameMode.CREATIVE)) {
            run(gameMode, player -> {
                player.set(9, STONE, 3);
                player.click(Click.MIDDLE, 9);
                player.assertItem(9, STONE, 3);
                player.assertCursor(gameMode == GameMode.CREATIVE ? STONE : 0, gameMode == GameMode.CREATIVE ? 64 : 0);
            });
        }
    }

    @Test
    void creativeDropIsSentAsAnItem() {
        run(GameMode.CREATIVE, player -> {
            player.set(9, STONE, 3);
            player.click(Click.DROP_ONE, 9);

            player.assertItem(9, STONE, 2);
            ServerboundSetCreativeModeSlotPacket drop = assertInstanceOf(ServerboundSetCreativeModeSlotPacket.class, player.sent.getFirst());
            assertEquals(-1, drop.getSlot());
            assertEquals(1, drop.getClickedItem().getAmount());
            assertEquals(9, assertInstanceOf(ServerboundSetCreativeModeSlotPacket.class, player.sent.get(1)).getSlot());
        });
    }

    @Test
    void invalidSlotsAreIgnored() {
        run(GameMode.SURVIVAL, player -> {
            player.click(new ItemStackRequestSlotData(ContainerSlotType.CURSOR, 0, 0, new FullContainerName(ContainerSlotType.CURSOR, null)), Click.LEFT);
            player.click(slot(ContainerSlotType.INVENTORY, 500), Click.LEFT);
            player.click(slot(ContainerSlotType.INVENTORY, -1), Click.LEFT);
            assertTrue(player.sent.isEmpty());
        });
    }

    private static void run(GameMode gameMode, Consumer<Player> test) {
        try (MockedStatic<GeyserLocale> ignored = mockStatic(GeyserLocale.class);
             MockedStatic<InventoryUtils> inventoryUtils = mockStatic(InventoryUtils.class, CALLS_REAL_METHODS)) {
            inventoryUtils.when(() -> InventoryUtils.updateCursor(any())).thenAnswer(call -> null);
            mockContext(() -> test.accept(new Player(gameMode)));
        }
    }

    private static ItemStackRequestSlotData slot(ContainerSlotType type, int slot) {
        return new ItemStackRequestSlotData(type, slot, 0, new FullContainerName(type, null));
    }

    private static class Player {
        private final GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        private final PlayerInventory inventory;
        private final List<Packet> sent = new ArrayList<>();

        private Player(GameMode gameMode) {
            when(session.getGameMode()).thenReturn(gameMode);
            when(session.takeInventoryClick()).thenReturn(true);
            when(session.isEmulatePost1_16Logic()).thenReturn(true);
            doAnswer(call -> sent.add(call.getArgument(0))).when(session).sendDownstreamGamePacket(any());
            inventory = new PlayerInventory(session);
            when(session.getPlayerInventory()).thenReturn(inventory);
        }

        private GeyserItemStack item(int id, int amount) {
            DataComponents components = new DataComponents(new HashMap<>());
            components.put(DataComponentTypes.MAX_STACK_SIZE, 64);
            return GeyserItemStack.of(session, id, amount, components);
        }

        private void set(int slot, int id, int amount) {
            inventory.setItem(slot, item(id, amount), session);
        }

        private void setCursor(int id, int amount) {
            inventory.setCursor(item(id, amount), session);
        }

        private void click(Click click, int javaSlot) {
            this.click(switch (javaSlot) {
                case PlayerInventory.OFFHAND_SLOT -> slot(ContainerSlotType.OFFHAND, 1);
                default -> javaSlot >= 36 ? slot(ContainerSlotType.HOTBAR, javaSlot - 36) : slot(ContainerSlotType.INVENTORY, javaSlot);
            }, click);
        }

        private void click(ItemStackRequestSlotData slotData, Click click) {
            InventoryTranslator<PlayerInventory> translator = spy(InventoryTranslator.PLAYER_INVENTORY_TRANSLATOR);
            doNothing().when(translator).updateSlot(any(), any(), anyInt());
            translator.translateClick(session, inventory, slotData, click);
        }

        private ServerboundContainerClickPacket sentClick() {
            return assertInstanceOf(ServerboundContainerClickPacket.class, sent.getLast());
        }

        private void assertItem(int slot, int id, int amount) {
            assertStack(inventory.getItem(slot), id, amount);
        }

        private void assertCursor(int id, int amount) {
            assertStack(inventory.getCursor(), id, amount);
        }

        private static void assertStack(GeyserItemStack item, int id, int amount) {
            assertEquals(amount == 0 ? "empty" : id + " x" + amount, item.isEmpty() ? "empty" : item.getJavaId() + " x" + item.getAmount());
        }
    }
}
