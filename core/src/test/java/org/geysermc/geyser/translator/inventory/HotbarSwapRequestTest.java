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

package org.geysermc.geyser.translator.inventory;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.PlaceAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.SwapAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponse;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.Container;
import org.geysermc.geyser.inventory.Generic9X3Container;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.text.GeyserLocale;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.MoveToHotbarAction;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Swap requests a Bedrock client sends with the pocket screen layout, whose inventory panel is one HOTBAR_AND_INVENTORY grid
 * and whose armor tab has the offhand slot.
 */
class HotbarSwapRequestTest {
    // Single chest menu: chest 0-26, inventory 27-53, hotbar 54-62
    private static final int CHEST_SLOT_0 = 0;
    private static final int HOTBAR_SLOT_3 = 57;
    private static final int LAST_INVENTORY_SLOT = 53;

    private static boolean bootstrapped;

    private PlayerInventory playerInventory;
    private Container chest;
    private ItemStackResponse response;

    // Needs the API that mockContext registers
    @SuppressWarnings("unchecked")
    private static void bootstrapJavaRegistries() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;
        try {
            // The translators look up log strings while loading
            java.lang.reflect.Field locale = GeyserLocale.class.getDeclaredField("DEFAULT_LOCALE");
            locale.setAccessible(true);
            locale.set(null, "en_US");
            java.lang.reflect.Field mappings = GeyserLocale.class.getDeclaredField("LOCALE_MAPPINGS");
            mappings.setAccessible(true);
            ((java.util.Map<String, java.util.Properties>) mappings.get(null)).put("en_US", new java.util.Properties());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        // Another test in this JVM may have set up the built-in registries already
        if (BuiltInJavaRegistries.ITEM.size() == 0) {
            BuiltInJavaRegistries.bootstrap();
            BuiltInJavaRegistries.freeze();
        }
        // The translator table holds a shulker box translator
        Registries.BLOCK_ENTITIES.load();
    }

    @Test
    void cursorToHotbarClicksTheHotbarSlot() {
        // A held item swapped onto a hotbar slot that holds another item
        List<ServerboundContainerClickPacket> clicks = run(slot(ContainerSlotType.CURSOR, 0), slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 3));
        assertEquals(1, clicks.size());
        assertEquals(HOTBAR_SLOT_3, clicks.get(0).getSlot());
        assertEquals(ContainerActionType.CLICK_ITEM, clicks.get(0).getAction());
        assertEquals(ClickItemAction.LEFT_CLICK, clicks.get(0).getParam());
    }

    @Test
    void slotToHotbarUsesTheHotbarKey() {
        List<ServerboundContainerClickPacket> clicks = run(slot(ContainerSlotType.LEVEL_ENTITY, 0), slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 3));
        assertEquals(1, clicks.size());
        assertEquals(CHEST_SLOT_0, clicks.get(0).getSlot());
        assertEquals(ContainerActionType.MOVE_TO_HOTBAR_SLOT, clicks.get(0).getAction());
        assertEquals(MoveToHotbarAction.SLOT_4, clicks.get(0).getParam());
    }

    @Test
    void slotToOffhandUsesTheOffhandKey() {
        List<ServerboundContainerClickPacket> clicks = run(slot(ContainerSlotType.LEVEL_ENTITY, 0), slot(ContainerSlotType.OFFHAND, 1));
        assertEquals(1, clicks.size());
        assertEquals(CHEST_SLOT_0, clicks.get(0).getSlot());
        assertEquals(ContainerActionType.MOVE_TO_HOTBAR_SLOT, clicks.get(0).getAction());
        assertEquals(MoveToHotbarAction.OFF_HAND, clicks.get(0).getParam());
        assertTrue(chest.getItem(CHEST_SLOT_0).is(Items.SHIELD));
        assertTrue(playerInventory.getOffhand().is(Items.DIRT));
        assertEquals(ItemStackResponseStatus.OK, response.getResult());
        assertTrue(response.getContainers().stream().anyMatch(container -> container.getContainer() == ContainerSlotType.OFFHAND
            && container.getItems().get(0).getSlot() == 1 && container.getItems().get(0).getStackNetworkId() == playerInventory.getOffhand().getNetId()));
    }

    @Test
    void cursorToOffhandGoesThroughAnEmptySlot() {
        // Java can't swap the cursor with the offhand outside the player's own inventory
        List<ServerboundContainerClickPacket> clicks = run(slot(ContainerSlotType.CURSOR, 0), slot(ContainerSlotType.OFFHAND, 1));
        assertEquals(3, clicks.size());
        for (ServerboundContainerClickPacket click : clicks) {
            assertEquals(LAST_INVENTORY_SLOT, click.getSlot());
        }
        assertEquals(ContainerActionType.CLICK_ITEM, clicks.get(0).getAction());
        assertEquals(MoveToHotbarAction.OFF_HAND, clicks.get(1).getParam());
        assertEquals(ContainerActionType.CLICK_ITEM, clicks.get(2).getAction());
        assertTrue(playerInventory.getCursor().is(Items.SHIELD));
        assertTrue(playerInventory.getOffhand().is(Items.OAK_PLANKS));
        assertTrue(chest.getItem(LAST_INVENTORY_SLOT).isEmpty());
        assertEquals(ItemStackResponseStatus.OK, response.getResult());
    }

    @Test
    void wholeOffhandStackToAnEmptySlotUsesTheOffhandKey() {
        List<ServerboundContainerClickPacket> clicks = run(new PlaceAction(1, slot(ContainerSlotType.OFFHAND, 1), slot(ContainerSlotType.LEVEL_ENTITY, 1)));
        assertEquals(1, clicks.size());
        assertEquals(1, clicks.get(0).getSlot());
        assertEquals(MoveToHotbarAction.OFF_HAND, clicks.get(0).getParam());
        assertTrue(chest.getItem(1).is(Items.SHIELD));
        assertTrue(playerInventory.getOffhand().isEmpty());
        assertEquals(ItemStackResponseStatus.OK, response.getResult());
    }

    @Test
    void partStackToTheOffhandIsRejected() {
        // Java's offhand swap key always moves whole stacks
        List<ServerboundContainerClickPacket> clicks = run(new PlaceAction(2, slot(ContainerSlotType.LEVEL_ENTITY, 0), slot(ContainerSlotType.OFFHAND, 1)));
        assertTrue(clicks.isEmpty());
        assertEquals(ItemStackResponseStatus.ERROR, response.getResult());
    }

    private static ItemStackRequestSlotData slot(ContainerSlotType type, int slot) {
        return new ItemStackRequestSlotData(type, slot, -1, new FullContainerName(type, null));
    }

    private List<ServerboundContainerClickPacket> run(ItemStackRequestSlotData source, ItemStackRequestSlotData destination) {
        return run(new SwapAction(source, destination));
    }

    private List<ServerboundContainerClickPacket> run(ItemStackRequestAction action) {
        List<ServerboundContainerClickPacket> clicks = new ArrayList<>();
        mockContext(context -> {
            // The block entity registry finds its classes through a generated resource list
            GeyserBootstrap bootstrap = mock(GeyserBootstrap.class, CALLS_REAL_METHODS);
            when(context.mockOrSpy(GeyserImpl.class).getBootstrap()).thenReturn(bootstrap);
            bootstrapJavaRegistries();

            GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            playerInventory = new PlayerInventory(session);
            when(session.getPlayerInventory()).thenReturn(playerInventory);
            when(session.locale()).thenReturn("en_us");
            when(session.takeInventoryClick()).thenReturn(true);
            when(session.isEmulatePost1_16Logic()).thenReturn(true);
            doAnswer(invocation -> {
                if (invocation.getArgument(0) instanceof ServerboundContainerClickPacket click) {
                    clicks.add(click);
                }
                return null;
            }).when(session).sendDownstreamGamePacket(any());

            chest = new Generic9X3Container(session, "Chest", 1, 27, ContainerType.GENERIC_9X3);
            chest.setItem(CHEST_SLOT_0, GeyserItemStack.of(session, Items.DIRT.javaId(), 5), session);
            chest.setItem(HOTBAR_SLOT_3, GeyserItemStack.of(session, Items.STONE.javaId(), 10), session);
            playerInventory.setItem(PlayerInventory.OFFHAND_SLOT, GeyserItemStack.of(session, Items.SHIELD.javaId(), 1), session);
            if (action instanceof SwapAction swap && swap.getSource().getContainerName().getContainer() == ContainerSlotType.CURSOR) {
                playerInventory.setCursor(GeyserItemStack.of(session, Items.OAK_PLANKS.javaId(), 4), session);
            }

            ItemStackRequest request = new ItemStackRequest(1, new ItemStackRequestAction[]{action}, new String[0]);
            @SuppressWarnings("unchecked")
            InventoryTranslator<Container> translator = (InventoryTranslator<Container>) InventoryTranslator.inventoryTranslator(ContainerType.GENERIC_9X3);
            response = translator.translateRequest(session, chest, request);
        });
        return clicks;
    }
}
