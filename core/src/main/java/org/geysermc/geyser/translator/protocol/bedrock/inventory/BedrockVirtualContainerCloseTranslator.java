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

package org.geysermc.geyser.translator.protocol.bedrock.inventory;

import org.cloudburstmc.protocol.bedrock.packet.VirtualContainerClosePacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.inventory.holder.VirtualInventoryHolder;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.util.InventoryUtils;

import java.util.concurrent.TimeUnit;

@Translator(packet = VirtualContainerClosePacket.class)
public class BedrockVirtualContainerCloseTranslator extends PacketTranslator<VirtualContainerClosePacket> {
    @Override
    public void translate(GeyserSession session, VirtualContainerClosePacket packet) {
        GeyserImpl.getInstance().getLogger().debug("Virtual Container Close");
        GeyserImpl.getInstance().getLogger().debug(session, packet.toString());

        // Client wants close confirmation, we'll just send whatever session ID
        // the client sent, since the client *needs* to clean up
        VirtualContainerClosePacket confirmPacket = new VirtualContainerClosePacket();
        confirmPacket.setSessionId(packet.getSessionId());
        confirmPacket.setKind(VirtualContainerClosePacket.Kind.CONFIRMED);
        confirmPacket.setCause(VirtualContainerClosePacket.Cause.UNKNOWN);
        session.sendUpstreamPacket(confirmPacket);

        boolean retryContainer = false;
        switch (packet.getCause()) {
            case UNKNOWN -> {
                // TODO this is unknown, so it is unknown to me as to how to handle this
                // we'll just retry and hope the client isn't picky
                retryContainer = true;
            }
            case SERVER_REQUESTED -> {
                // TODO I believe this is the value the client would send when the server (us) have
                // told it to close, which is good, so we don't want to retry this container
            }
            case USER_BUSY, CLIENT_NOT_READY -> {
                retryContainer = true;
                // According to packet docs, they mean the same thing
            }
            case INVALID_CONTENTS -> {
                // gulp, we did something wrong and retrying *probably* won't fix this
                // TODO how do we handle this
            }
            case UI_CREATION_FAILED -> {
                // also gulp, the UI for some reason can't be created and I get the feeling
                // retrying won't fix it TODO how do we handle this
            }
            case UI_CANCELLED -> {
                // TODO what does this mean exactly?
            }
        }

        session.setClosingInventory(false);

        int bedrockId = VirtualInventoryHolder.getClosingContainerId(packet.getSessionId());

        // -1 means no container was found
        InventoryHolder<? extends Inventory> holder = session.getInventoryHolder();
        if (bedrockId == -1) {
            if (holder != null) {
                bedrockId = holder.bedrockId();
            } else {
                // We can't continue here, we simply don't know the ID of this container
                return;
            }
        }

        if (retryContainer && holder != null) {
            if (holder.bedrockId() == session.getPendingOrCurrentBedrockInventoryId()) {
                // If virtual inventories are opened too quickly, they can be occasionally rejected
                // We just try and queue a new one.
                holder.inventory().setDisplayed(false);
                // Before making another attempt to re-open, let's make sure we actually need this inventory open.
                if (holder.containerOpenAttempts() < 7) {
                    holder.incrementContainerOpenAttempts();
                    holder.pending(true);

                    session.scheduleInEventLoop(() -> {
                        InventoryUtils.scheduleInventoryOpen(session);
                        GeyserImpl.getInstance().getLogger().debug(session, "Unable to open a virtual container, sent another latency packet!");
                    }, 150, TimeUnit.MILLISECONDS);
                    return;
                } else {
                    GeyserImpl.getInstance().getLogger().warning(session.bedrockUsername() + " exceeded 7 attempts to open a virtual container!");
                    GeyserImpl.getInstance().getLogger().debug(session, packet + " " + holder.inventory().getClass().getSimpleName());

                    // Prevent inventory deadlocks by letting the code below close the inventory
                    bedrockId = holder.bedrockId();
                }
            }
        }

        if (holder != null) {
            // Send close confirmation to Java edition if container closing is client-initiated
            if (bedrockId == holder.bedrockId()) {
                InventoryUtils.sendJavaContainerClose(holder);
                InventoryUtils.closeInventory(session, holder, false);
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
