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

package org.geysermc.geyser.network.client;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.geysermc.geyser.api.network.ClientProtocol;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.network.client.message.AnvilCostMessage;
import org.geysermc.geyser.network.client.message.BeaconBaseBlocksMessage;
import org.geysermc.geyser.network.client.message.ChatMessage;
import org.geysermc.geyser.network.client.message.CommandSuggestionsMessage;
import org.geysermc.geyser.network.client.message.CommandSuggestionsRequestMessage;
import org.geysermc.geyser.network.client.message.ContainerClickMessage;
import org.geysermc.geyser.network.client.message.DimensionHeightMessage;
import org.geysermc.geyser.network.client.message.EntityGlowMessage;
import org.geysermc.geyser.network.client.message.FurnaceCookTimeMessage;
import org.geysermc.geyser.network.client.message.ItemFrameMessage;
import org.geysermc.geyser.network.client.message.MobEffectMessage;

/**
 * Represents the Geyser client protocol.
 */
public final class GeyserClientProtocol {
    public static final ClientProtocol PROTOCOL = ClientProtocol.builder("geyser")
            .message(0, ChatMessage.class)
            .message(1, EntityGlowMessage.class)
            .message(2, MobEffectMessage.class)
            .message(3, CommandSuggestionsRequestMessage.class, CommandSuggestionsRequestMessage::new)
            .message(4, CommandSuggestionsMessage.class)
            .message(5, ContainerClickMessage.class, ContainerClickMessage::new)
            .message(6, AnvilCostMessage.class)
            .message(7, FurnaceCookTimeMessage.class)
            .message(8, BeaconBaseBlocksMessage.class)
            .message(9, ItemFrameMessage.class)
            .message(10, DimensionHeightMessage.class)
            .build();

    private GeyserClientProtocol() {
    }

    /**
     * Gets the ID of an entity in client messages, which is 0 for the player,
     * as a proxy can change the ID of the player.
     *
     * @param entity the entity
     * @return the entity ID of an entity in client messages
     */
    public static long entityId(@NonNull Entity entity) {
        return entity == entity.getSession().getPlayerEntity() ? 0 : entity.geyserId();
    }
}
