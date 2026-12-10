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

package org.geysermc.geyser.entity.type;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket;

/**
 * I can haz lead
 * (The item, not the mineral)
 */
public interface Leashable {
    void setLeashHolderBedrockId(long bedrockId);

    long leashHolderBedrockId();

    default boolean canBeLeashed() {
        return true;
    }

    default boolean isLeashed() {
        return leashHolderBedrockId() != -1L;
    }

    /**
     * Shows the leash from this entity to the holder, or removes it if the holder is null. The Bedrock client draws
     * the rope from {@code LEASH_HOLDER}.
     */
    default void setLeashHolder(@Nullable Entity holder) {
        Entity self = (Entity) this;
        if (holder == null) {
            if (!isLeashed()) {
                return;
            }
            self.setFlag(EntityFlag.LEASHED, false);
            setLeashHolderBedrockId(-1L);
            self.updateBedrockMetadata();
            EntityEventPacket eventPacket = new EntityEventPacket();
            eventPacket.setRuntimeEntityId(self.geyserId());
            eventPacket.setType(EntityEventType.REMOVE_LEASH);
            eventPacket.setData(0);
            self.getSession().sendUpstreamPacket(eventPacket);
        } else {
            self.setFlag(EntityFlag.LEASHED, true);
            setLeashHolderBedrockId(holder.geyserId());
            self.updateBedrockMetadata();
        }
    }
}
