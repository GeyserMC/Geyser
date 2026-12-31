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

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.kyori.adventure.text.Component;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;

import java.util.BitSet;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

// Paper can skip a queued menu close if the Java connection has already ended.
final class CraftingReturn {
    private final GeyserSession session;
    private final Int2IntOpenHashMap missing = new Int2IntOpenHashMap();
    private final int[] items = new int[45];
    private final int[] counts = new int[45];
    private final BitSet occupied = new BitSet(5);
    private InventoryHolder<?> closing;
    private int snapshotState;
    private ScheduledFuture<?> deadline;
    private Component reason;

    CraftingReturn(GeyserSession session) {
        this.session = session;
    }

    boolean waiting() {
        return deadline != null;
    }

    // Capture the menu before an ordinary close clears the local grid and cursor.
    void watch(InventoryHolder<?> holder) {
        if (waiting()) {
            return;
        }
        int size = holder.translator().getGridSize();
        if (size != 4 && size != 9) {
            return;
        }
        var player = session.getPlayerInventory();
        expect(player.getCursor());
        for (int slot = 1; slot <= size; slot++) {
            var input = holder.inventory().getItem(slot);
            expect(input);
            if (size == 4 && !input.isEmpty()) {
                occupied.set(slot);
            }
        }
        if (missing.isEmpty() && session.getConfirmedCraft() == null) {
            return;
        }
        for (int slot = 9; slot <= 44; slot++) {
            var item = player.getItem(slot);
            items[slot] = item.hasNonBaseComponents() ? -1 : item.getJavaId();
            counts[slot] = item.getAmount();
        }
        closing = holder;
        snapshotState = holder.inventory().getStateId();
        // Only the Java connection waits. Geyser's session tasks stop on Bedrock disconnect.
        deadline = session.getTickEventLoop().schedule(this::finish, 2, TimeUnit.SECONDS);
    }

    boolean close(Component reason) {
        if (!session.getDownstream().isState(ProtocolState.GAME)) {
            return false;
        }
        if (!waiting()) {
            var holder = session.getInventoryHolder();
            if (holder == null || holder.pending() || session.isClosingInventory()) {
                return false;
            }
            try {
                InventoryUtils.sendJavaContainerClose(holder);
            } catch (RuntimeException e) {
                finish();
                session.getGeyser().getLogger().debug("Unable to close interrupted craft: %s", e);
                return false;
            }
        }
        this.reason = reason;
        return waiting();
    }

    private void expect(GeyserItemStack item) {
        if (!item.isEmpty()) {
            missing.addTo(item.hasNonBaseComponents() ? -1 : item.getJavaId(), item.getAmount());
        }
    }

    private void expect(ItemStack item) {
        if (item != null) {
            missing.addTo(item.getDataComponentsPatch() == null ? item.getId() : -1, item.getAmount());
        }
    }

    // A pickup already in flight can finish after watch(). A full menu changes what is owed,
    // but only subsequent player inventory updates can confirm that the items came back.
    void observeContent(ClientboundContainerSetContentPacket packet) {
        var slots = packet.getItems();
        if (!waiting() || session.getInventoryHolder() != closing || packet.getContainerId() != closing.javaId()
                || slots.length != closing.inventory().getSize() || packet.getStateId() <= snapshotState) {
            return;
        }
        snapshotState = packet.getStateId();
        int size = closing.translator().getGridSize();
        missing.clear();
        occupied.clear();
        expect(packet.getCarriedItem());
        for (int slot = 1; slot <= size; slot++) {
            expect(slots[slot]);
            if (size == 4 && slots[slot] != null) {
                occupied.set(slot);
            }
        }
        int offset = size == 9 ? 1 : 0;
        for (int slot = 9; slot <= 44; slot++) {
            store(slot, slots[slot + offset]);
        }
    }

    void returned(ClientboundContainerSetSlotPacket packet) {
        int slot = packet.getSlot();
        if (!waiting() || missing.isEmpty() || packet.getContainerId() != 0) {
            return;
        }
        // Menu zero reports the 2x2 grid clearing. A table's input slots are in a different menu.
        if (slot >= 1 && slot <= 4) {
            occupied.set(slot, packet.getItem() != null);
        } else if (slot >= 9 && slot <= 44) {
            updateBagSlot(slot, packet);
        } else {
            return;
        }
        if (occupied.isEmpty() && missing.values().intStream().allMatch(count -> count == 0)) {
            finish();
        }
    }

    private void updateBagSlot(int slot, ClientboundContainerSetSlotPacket packet) {
        // Replace this slot's contribution. A repeat or correction is not another return.
        if (missing.containsKey(items[slot])) {
            missing.addTo(items[slot], counts[slot]);
        }
        store(slot, packet.getItem());
        if (missing.containsKey(items[slot])) {
            missing.addTo(items[slot], -counts[slot]);
        }
    }

    private void store(int slot, ItemStack item) {
        items[slot] = item == null || item.getDataComponentsPatch() != null ? 0 : item.getId();
        counts[slot] = item == null ? 0 : item.getAmount();
    }

    private void finish() {
        if (deadline != null) {
            deadline.cancel(false);
            deadline = null;
        }
        if (session.craftingReturn == this) {
            session.craftingReturn = null;
        }
        if (reason != null && !session.getDownstream().isClosed()) {
            session.getDownstream().disconnect(reason);
        }
    }
}
