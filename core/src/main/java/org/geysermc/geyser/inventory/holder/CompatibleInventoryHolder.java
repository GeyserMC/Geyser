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

import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.geysermc.geyser.inventory.Container;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.level.block.type.BlockState;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.session.GeyserSession;

public class CompatibleInventoryHolder extends InventoryHolder {
    private final BlockInventoryHolder blockHolder;
    private final VirtualInventoryHolder virtualHolder;

    public CompatibleInventoryHolder(BlockInventoryHolder blockHolder, VirtualInventoryHolder virtualHolder) {
        this.blockHolder = blockHolder;
        this.virtualHolder = virtualHolder;
    }

    @Override
    public boolean canReuseContainer(GeyserSession session, Container container, Container oldInventory) {
        if (supportsVirtualContainers(session)) {
            return virtualHolder.canReuseContainer(session, container, oldInventory);
        }
        return blockHolder.canReuseContainer(session, container, oldInventory);
    }

    @Override
    public boolean prepareInventory(GeyserSession session, Container container) {
        if (supportsVirtualContainers(session)) {
            return virtualHolder.prepareInventory(session, container);
        }
        return blockHolder.prepareInventory(session, container);
    }

    @Override
    public void openInventory(GeyserSession session, Container container) {
        if (supportsVirtualContainers(session)) {
            virtualHolder.openInventory(session, container);
            return;
        }
        blockHolder.openInventory(session, container);
    }

    @Override
    public void closeInventory(GeyserSession session, Container container, ContainerType containerType) {
        if (supportsVirtualContainers(session)) {
            virtualHolder.closeInventory(session, container, containerType);
            return;
        }
        blockHolder.closeInventory(session, container, containerType);
    }

    private boolean supportsVirtualContainers(GeyserSession session) {
        return GameProtocol.is26_70orHigher(session.protocolVersion());
    }
}
