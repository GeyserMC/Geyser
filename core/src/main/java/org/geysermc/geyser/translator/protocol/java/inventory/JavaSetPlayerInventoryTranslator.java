/*
 * Copyright (c) 2024 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.protocol.java.inventory;

import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;

@Translator(packet = ClientboundSetPlayerInventoryPacket.class)
public class JavaSetPlayerInventoryTranslator extends PacketTranslator<ClientboundSetPlayerInventoryPacket> {

    @Override
    public void translate(GeyserSession session, ClientboundSetPlayerInventoryPacket packet) {
        int slot = toMenuSlot(packet.getSlot());
        if (slot == -1) {
            // The player's "body" / "saddle" slots have no place in the player inventory menu
            // https://github.com/GeyserMC/Geyser/issues/6118
            session.getGeyser().getLogger().debug("Ignoring ClientboundSetPlayerInventoryPacket for inventory slot " + packet.getSlot());
            return;
        }

        GeyserItemStack newItem = GeyserItemStack.from(session, packet.getContents());
        session.getBundleCache().initialize(newItem);
        session.getPlayerInventory().setItem(slot, newItem, session);
        session.getPlayerInventoryHolder().updateSlot(slot);
        if (session.getConfirmedCraft() != null) {
            session.getConfirmedCraft().playerWrite(slot);
        }
    }

    /**
     * Maps a Java {@code Inventory} index (as used by this packet) to the player inventory menu slot that Geyser stores.
     * Vanilla sends hotbar/main slots and the offhand (40) here, when it returns an item to the inventory.
     *
     * @return the menu slot, or -1 if the index has no slot in the player inventory menu
     */
    static int toMenuSlot(int inventorySlot) {
        if (inventorySlot >= 0 && inventorySlot <= 8) {
            return inventorySlot + 36; // hotbar
        }
        if (inventorySlot <= 35 && inventorySlot >= 9) {
            return inventorySlot; // main inventory
        }
        if (inventorySlot >= 36 && inventorySlot <= 39) {
            return 44 - inventorySlot; // armor: feet (36) is menu slot 8, head (39) is menu slot 5
        }
        if (inventorySlot == 40) {
            return 45; // offhand
        }
        return -1;
    }
}
