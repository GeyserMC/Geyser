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

import io.netty.buffer.Unpooled;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageHandler;
import org.geysermc.geyser.api.network.message.MessagePriority;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.inventory.click.Click;
import org.geysermc.geyser.network.client.message.CommandSuggestionsRequestMessage;
import org.geysermc.geyser.network.client.message.ContainerClickMessage;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundCommandSuggestionPacket;

import java.util.function.BiConsumer;

/**
 * Handles Geyser's own messages from custom clients, after the handlers of extensions.
 */
public final class ClientMessageHandler {
    /**
     * The longest input the Java server accepts
     */
    private static final int MAX_SUGGESTION_INPUT = 32500;

    private ClientMessageHandler() {
    }

    public static void registerHandlers(@NonNull GeyserSession session) {
        registerHandler(session, ClientCapability.COMMAND_SUGGESTIONS, CommandSuggestionsRequestMessage.class, ClientMessageHandler::requestSuggestions);
        registerHandler(session, ClientCapability.INVENTORY_CLICKS, ContainerClickMessage.class, ClientMessageHandler::clickContainer);
    }

    private static <M extends Message.Simple> void registerHandler(GeyserSession session, ClientCapability capability, Class<M> messageType, BiConsumer<GeyserSession, M> handler) {
        if (!session.client().supports(capability)) {
            return;
        }

        session.getNetwork().defineClientMessage(GeyserClientProtocol.PROTOCOL, messageType)
                .serverbound(MessagePriority.LAST, message -> {
                    handler.accept(session, message);
                    return MessageHandler.State.UNHANDLED;
                })
                .register();
    }

    private static void requestSuggestions(GeyserSession session, CommandSuggestionsRequestMessage message) {
        if (message.input().length() > MAX_SUGGESTION_INPUT) {
            return;
        }

        session.setSuggestionRequestId(message.requestId());
        session.sendDownstreamGamePacket(new ServerboundCommandSuggestionPacket(message.requestId(), message.input()));
    }

    private static void clickContainer(GeyserSession session, ContainerClickMessage message) {
        InventoryHolder<?> holder = session.getInventoryHolder();
        ContainerSlotType slotType = readSlotType(session, message.slotType());
        Click click = readClick(message);
        if (holder == null || slotType == null || click == null) {
            return;
        }

        holder.translateClick(new ItemStackRequestSlotData(slotType, message.slot(), 0, new FullContainerName(slotType, null)), click);
    }

    private static @Nullable ContainerSlotType readSlotType(GeyserSession session, int id) {
        if (id < 0 || id > Byte.MAX_VALUE) {
            return null;
        }

        try {
            return session.getUpstream().getCodecHelper().readContainerSlotType(Unpooled.wrappedBuffer(new byte[]{(byte) id}));
        } catch (NullPointerException e) {
            return null; // Unknown slot type
        }
    }

    private static @Nullable Click readClick(ContainerClickMessage message) {
        return switch (message.click()) {
            case 0 -> Click.LEFT;
            case 1 -> Click.RIGHT;
            case 2 -> Click.LEFT_SHIFT;
            case 3 -> Click.RIGHT_SHIFT;
            case 4 -> Click.MIDDLE;
            case 5 -> Click.DOUBLE;
            case 6 -> Click.DROP_ONE;
            case 7 -> Click.DROP_ALL;
            case 8 -> message.hotbarSlot() >= 0 && message.hotbarSlot() <= 8 ? Click.swapToHotbar(message.hotbarSlot()) : null;
            case 9 -> Click.SWAP_TO_OFFHAND;
            default -> null;
        };
    }
}
