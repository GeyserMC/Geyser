/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.session;

import io.netty.channel.embedded.EmbeddedChannel;
import net.kyori.adventure.text.Component;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.text.GeyserLocale;
import org.geysermc.geyser.translator.inventory.ConfirmedCraft;
import org.geysermc.geyser.translator.inventory.CraftingInventoryTranslator;
import org.geysermc.geyser.translator.inventory.InventoryTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClosePacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class CraftingReturnTest {
    private final EmbeddedChannel loop = new EmbeddedChannel();
    private final GeyserSession session = mock(GeyserSession.class);
    private final DownstreamSession downstream = mock(DownstreamSession.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Component reason = Component.text("Disconnected");

    @BeforeAll
    static void loadInventoryTranslators() {
        mockContext(() -> {
            if (!Registries.BLOCK_ENTITIES.loaded()) {
                var bootstrap = mock(GeyserBootstrap.class);
                when(GeyserImpl.getInstance().getBootstrap()).thenReturn(bootstrap);
                when(bootstrap.getResourceOrThrow(anyString())).thenAnswer(call ->
                        CraftingReturnTest.class.getClassLoader().getResourceAsStream(call.getArgument(0)));
                Registries.BLOCK_ENTITIES.load();
            }
            try (var locale = mockStatic(GeyserLocale.class)) {
                locale.when(() -> GeyserLocale.getLocaleStringLog(anyString())).thenAnswer(call -> call.getArgument(0));
                assertEquals(4, InventoryTranslator.PLAYER_INVENTORY_TRANSLATOR.getGridSize());
            }
        });
    }

    CraftingReturnTest() {
        loop.freezeTime();
        when(session.getTickEventLoop()).thenReturn(loop.eventLoop());
        when(session.getDownstream()).thenReturn(downstream);
        when(downstream.isState(ProtocolState.GAME)).thenReturn(true);
        when(session.getPlayerInventory()).thenReturn(inventory);
        doCallRealMethod().when(session).setInventoryHolder(any());
        doCallRealMethod().when(session).beforeInventoryClose(any());
        when(session.getInventoryHolder()).thenCallRealMethod();
        session.setInventoryHolder(new InventoryHolder<>(session, inventory, InventoryTranslator.PLAYER_INVENTORY_TRANSLATOR));
        session.craftingReturn = new CraftingReturn(session);
        when(inventory.shouldConfirmContainerClose()).thenReturn(true);
        when(inventory.getItem(anyInt())).thenReturn(GeyserItemStack.EMPTY);
        when(inventory.getCursor()).thenReturn(GeyserItemStack.EMPTY);
    }

    private static GeyserItemStack stack(int id, int amount) {
        var stack = mock(GeyserItemStack.class);
        when(stack.getJavaId()).thenReturn(id);
        when(stack.getAmount()).thenReturn(amount);
        return stack;
    }

    private void interrupted() {
        doReturn(stack(1083, 4)).when(inventory).getCursor();
        doReturn(stack(1083, 4)).when(inventory).getItem(0);
        doReturn(stack(75, 15)).when(inventory).getItem(1);
        doReturn(stack(75, 15)).when(inventory).getItem(3);
        doReturn(stack(1083, 8)).when(inventory).getItem(36);
    }

    private CraftingReturn workbenchAfterPickups(int pickups) {
        var translator = assertInstanceOf(CraftingInventoryTranslator.class,
                InventoryTranslator.inventoryTranslator(ContainerType.CRAFTING));
        var table = spy(translator.createInventory(session, "Crafting", 1, ContainerType.CRAFTING));
        doReturn(stack(1083, 4)).when(table).getItem(0);
        doReturn(stack(75, 16 - pickups)).when(table).getItem(2);
        doReturn(stack(75, 16 - pickups)).when(table).getItem(5);
        doReturn(stack(1083, pickups * 4)).when(inventory).getCursor();
        doReturn(stack(1083, 8)).when(inventory).getItem(36);
        assertSame(inventory.getItem(36), table.getItem(37));
        session.setInventoryHolder(new InventoryHolder<>(session, table, translator));
        doCallRealMethod().when(session).setConfirmedCraft(any());
        session.setConfirmedCraft(mock(ConfirmedCraft.class));
        return session.craftingReturn;
    }

    private void expire() {
        loop.advanceTimeBy(10, TimeUnit.SECONDS);
        loop.runScheduledPendingTasks();
    }

    @Test
    void waitsForBothReturnsAndDoesNotDoubleCountDuplicates() {
        interrupted();
        var returns = session.craftingReturn;
        assertTrue(returns.close(reason));
        verify(session).sendDownstreamGamePacket(new ServerboundContainerClosePacket(0));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 31, 36, new ItemStack(1083, 12)));
        var partial = new ClientboundContainerSetSlotPacket(0, 32, 37, new ItemStack(75, 15));
        returns.returned(partial);
        returns.returned(partial);
        returns.returned(new ClientboundContainerSetSlotPacket(1, 33, 38, new ItemStack(75, 15)));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 34, 45, new ItemStack(75, 15)));
        verify(downstream, never()).disconnect(any());
        returns.returned(new ClientboundContainerSetSlotPacket(0, 35, 37, new ItemStack(75, 30)));
        verify(downstream, never()).disconnect(any());
        returns.returned(new ClientboundContainerSetSlotPacket(0, 36, 1, null));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 37, 3, null));
        verify(downstream).disconnect(reason);
        expire();
        verify(downstream).disconnect(reason);
    }

    @Test
    void slotClearsAndDuplicateCreditAreInsufficient() {
        interrupted();
        var returns = session.craftingReturn;
        assertTrue(returns.close(reason));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 40, 1, null));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 41, 3, null));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 42, 36, new ItemStack(1083, 12)));
        var partial = new ClientboundContainerSetSlotPacket(0, 43, 37, new ItemStack(75, 15));
        returns.returned(partial);
        returns.returned(partial);
        verify(downstream, never()).disconnect(any());
        returns.returned(new ClientboundContainerSetSlotPacket(0, 44, 38, new ItemStack(75, 15)));
        verify(downstream).disconnect(reason);
    }

    @Test
    void cancelledTablePickupWaitsForCorrectedPlayerSlots() {
        var returns = workbenchAfterPickups(1);
        session.setConfirmedCraft(null);
        assertTrue(returns.close(reason));
        verify(session).sendDownstreamGamePacket(new ServerboundContainerClosePacket(1));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 12, 37, new ItemStack(75, 30)));
        returns.returned(new ClientboundContainerSetSlotPacket(1, 13, 36, new ItemStack(1083, 12)));
        verify(downstream, never()).disconnect(any());
        var correction = new ClientboundContainerSetSlotPacket(0, 14, 37, new ItemStack(75, 15));
        returns.returned(correction);
        returns.returned(correction);
        returns.returned(new ClientboundContainerSetSlotPacket(0, 15, 36, new ItemStack(1083, 12)));
        verify(downstream, never()).disconnect(any());
        returns.returned(new ClientboundContainerSetSlotPacket(0, 16, 37, new ItemStack(75, 30)));
        verify(downstream).disconnect(reason);
    }

    @Test
    void escapeAfterTwoTablePickupsNeedsNoPlayerGridClears() {
        var returns = workbenchAfterPickups(2);
        InventoryUtils.sendJavaContainerClose(session.getInventoryHolder());
        session.setInventoryHolder(null);
        assertSame(returns, session.craftingReturn);
        assertTrue(returns.close(reason));
        verify(session).sendDownstreamGamePacket(new ServerboundContainerClosePacket(1));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 12, 36, new ItemStack(1083, 16)));
        verify(downstream, never()).disconnect(any());
        returns.returned(new ClientboundContainerSetSlotPacket(0, 13, 37, new ItemStack(75, 28)));
        verify(downstream).disconnect(reason);
        expire();
        verify(downstream).disconnect(reason);
    }

    @Test
    void delayedTablePickupRequiresNewBagCreditsAfterTheSnapshot() {
        var returns = workbenchAfterPickups(1);
        assertTrue(returns.close(reason));
        var slots = new ItemStack[46];
        slots[0] = new ItemStack(1083, 4);
        slots[2] = slots[5] = new ItemStack(75, 14);
        slots[37] = new ItemStack(1083, 8);
        returns.observeContent(new ClientboundContainerSetContentPacket(1, 23, slots, new ItemStack(1083, 8)));
        returns.observeContent(new ClientboundContainerSetContentPacket(0, 24, new ItemStack[46], null));
        returns.observeContent(new ClientboundContainerSetContentPacket(1, 22, new ItemStack[46], null));
        returns.observeContent(new ClientboundContainerSetContentPacket(1, 24, new ItemStack[10], null));
        returns.returned(new ClientboundContainerSetSlotPacket(0, 12, 36, new ItemStack(1083, 16)));
        verify(downstream, never()).disconnect(any());
        returns.returned(new ClientboundContainerSetSlotPacket(0, 13, 37, new ItemStack(75, 28)));
        verify(downstream).disconnect(reason);
    }

    @Test
    void bedrockDisconnectAfterEscapeReusesTheSentClose() {
        interrupted();
        InventoryUtils.sendJavaContainerClose(session.getInventoryHolder());
        session.setInventoryHolder(null);
        assertTrue(session.craftingReturn.close(reason));
        verify(session).sendDownstreamGamePacket(any());
        verify(downstream, never()).disconnect(any());
        expire();
        verify(downstream).disconnect(reason);
    }

    @Test
    void ordinaryCloseNeverEndsAConnectedSession() {
        interrupted();
        InventoryUtils.sendJavaContainerClose(session.getInventoryHolder());
        session.setInventoryHolder(null);
        expire();
        verify(downstream, never()).disconnect(any());
        assertNull(session.craftingReturn);
    }

    @Test
    void neverClosesAReplacementMenu() {
        interrupted();
        session.setInventoryHolder(new InventoryHolder<>(session, inventory, InventoryTranslator.PLAYER_INVENTORY_TRANSLATOR));
        assertNull(session.craftingReturn);
        verify(session, never()).sendDownstreamGamePacket(any());
    }

    @Test
    void javaDisconnectNeedsNoSecondDisconnect() {
        interrupted();
        assertTrue(session.craftingReturn.close(reason));
        when(downstream.isClosed()).thenReturn(true);
        expire();
        verify(downstream, never()).disconnect(any());
    }
}
