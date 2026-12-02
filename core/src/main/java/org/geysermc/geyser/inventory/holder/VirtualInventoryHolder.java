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

package org.geysermc.geyser.inventory.holder;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.packet.VirtualContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.VirtualContainerOpenPacket;
import org.geysermc.geyser.inventory.Container;
import org.geysermc.geyser.session.GeyserSession;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class VirtualInventoryHolder extends InventoryHolder {
    private static final Map<Long, Integer> SESSION_ID_MAP = new HashMap<>();
    private static long CURRENT_SESSION_ID = 1;

    private final long sessionId;
    private final int size;

    /**
     * Gets the bedrock container ID from a session ID and removes it from the map,
     * this method will return -1 if no container was found
     *
     * @param sessionId the session id of the virtual container
     * @return the bedrock container id
     */
    public static int getClosingContainerId(long sessionId) {
        return Objects.requireNonNullElse(SESSION_ID_MAP.remove(sessionId), -1);
    }

    public VirtualInventoryHolder(int size) {
        this.sessionId = CURRENT_SESSION_ID++;
        this.size = size;
    }

    @Override
    public boolean canReuseContainer(GeyserSession session, Container container, Container oldInventory) {
        // If the types and sizes match, the container can be reused
        return container.getContainerType() == oldInventory.getContainerType() &&
            container.getSize() == oldInventory.getSize();
    }

    @Override
    public boolean prepareInventory(GeyserSession session, Container container) {
        return true; // Virtual containers are always prepared (*insert sunglasses emoji*)
    }

    @Override
    public void openInventory(GeyserSession session, Container container) {
        int size = virtualSize(container);
        if (container.getContainerType() == null || size == -1) throw new IllegalArgumentException("Virtual containers can only be generic containers.");

        // Put the session ID in the map so it can be fetched when closing
        SESSION_ID_MAP.put(sessionId, container.getBedrockId());

        VirtualContainerOpenPacket packet = new VirtualContainerOpenPacket();
        packet.setContainerId(container.getBedrockId());
        packet.setSessionId(sessionId);
        packet.setTitle(container.getTitle());
        for (int i = 0; i < size; i++) {
            packet.getSlots().add(container.getItem(i).getItemData(session));
        }
        session.sendUpstreamPacket(packet);
    }

    @Override
    public void closeInventory(GeyserSession session, Container container, ContainerType containerType) {
        if (!container.isDisplayed()) return; // It's not being displayed, so it doesn't matter

        VirtualContainerClosePacket packet = new VirtualContainerClosePacket();
        packet.setSessionId(sessionId);
        packet.setCause(VirtualContainerClosePacket.Cause.SERVER_REQUESTED);
        packet.setKind(VirtualContainerClosePacket.Kind.REQUEST);
        session.sendUpstreamPacket(packet);
    }

    private int virtualSize(Container container) {
        if (container.getContainerType() == null) return -1;
        return switch (container.getContainerType()) {
            case GENERIC_9X1 -> 9;
            case GENERIC_9X2 -> 18;
            case GENERIC_9X3 -> 27;
            case GENERIC_9X4 -> 36;
            case GENERIC_9X5 -> 45;
            case GENERIC_9X6 -> 54;
            default -> -1;
        };
    }
}
