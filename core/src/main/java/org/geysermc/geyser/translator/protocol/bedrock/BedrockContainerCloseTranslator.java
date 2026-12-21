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

package org.geysermc.geyser.translator.protocol.bedrock;

import java.util.concurrent.TimeUnit;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.inventory.MerchantInventoryTranslator;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.util.InventoryUtils;

@Translator(packet = ContainerClosePacket.class)
public class BedrockContainerCloseTranslator extends PacketTranslator<ContainerClosePacket> {

    /**
     * Bedrock 26.70 closes a replacement container by itself if it opens right after the close acknowledgement.
     */
    private static final int CONTAINER_REOPEN_DELAY_MS = 300;

    @Override
    public void translate(GeyserSession session, ContainerClosePacket packet) {
        GeyserImpl.getInstance().getLogger().debug(session, packet.toString());
        byte bedrockId = packet.getId();

        //Client wants close confirmation
        session.sendUpstreamPacket(packet);
        session.setClosingInventory(false);

        // 1.21.70: Bedrock can reject opening inventories - in those cases it replies with -1
        InventoryHolder<? extends Inventory> holder = session.getInventoryHolder();
        if (bedrockId == -1 && holder != null) {
            // 1.16.200 - window ID is always -1 sent from Bedrock for merchant containers
            if (holder.translator() instanceof MerchantInventoryTranslator) {
                bedrockId = (byte) holder.bedrockId();
            } else if (holder.bedrockId() == session.getPendingOrCurrentBedrockInventoryId()) {
                // If virtual inventories are opened too quickly, they can be occasionally rejected
                // We just try and queue a new one.
                holder.inventory().setDisplayed(false);
                // Before making another attempt to re-open, let's make sure we actually need this inventory open.
                if (holder.containerOpenAttempts() < 7) {
                    holder.incrementContainerOpenAttempts();
                    holder.pending(true);

                    session.scheduleInEventLoop(() -> {
                        InventoryUtils.scheduleInventoryOpen(session);
                        GeyserImpl.getInstance().getLogger().debug(session, "Unable to open a virtual inventory, sent another latency packet!");
                    }, 150, TimeUnit.MILLISECONDS);
                    return;
                } else {
                    GeyserImpl.getInstance().getLogger().warning(session.bedrockUsername() + " exceeded 7 attempts to open a virtual inventory!");
                    GeyserImpl.getInstance().getLogger().debug(session, packet + " " + holder.inventory().getClass().getSimpleName());

                    // Prevent inventory deadlocks by letting the code below close the inventory
                    bedrockId = (byte) holder.bedrockId();
                }
            }
        }

        session.setPendingOrCurrentBedrockInventoryId(-1);

        if (holder != null) {
            // Send close confirmation to Java edition if container closing is client-initiated
            if (bedrockId == holder.bedrockId()) {
                InventoryUtils.sendJavaContainerClose(holder);
                InventoryUtils.closeInventory(session, holder, false);
                return;
            }

            if (session.getPendingInventoryOpenFuture() != null) {
                // Another close arrived during the delay; treat it as a client close so nothing gets stuck.
                InventoryUtils.sendJavaContainerClose(holder);
                InventoryUtils.closeInventory(session, holder, false);
                return;
            }

            if (holder.pending() && holder.delayAfterCloseAck()) {
                holder.delayAfterCloseAck(false);
                session.setPendingInventoryOpenFuture(session.scheduleInEventLoop(() -> {
                    session.setPendingInventoryOpenFuture(null);
                    if (session.getInventoryHolder() == holder && holder.pending()) {
                        InventoryUtils.openPendingInventory(session);
                    }
                }, CONTAINER_REOPEN_DELAY_MS, TimeUnit.MILLISECONDS));
                return;
            }

            // Try open a pending inventory
            InventoryUtils.openPendingInventory(session);
        } else {
            // We must wait until current inventory is closed to ensure the form displays
            // and is not immediately closed by the client
            session.getFormCache().resendAfterContainerClose();
        }
    }
}
