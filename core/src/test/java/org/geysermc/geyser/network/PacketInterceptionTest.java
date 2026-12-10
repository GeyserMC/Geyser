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

package org.geysermc.geyser.network;

import net.kyori.adventure.key.Key;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.geysermc.geyser.api.network.MessageDirection;
import org.geysermc.geyser.api.network.ProtocolState;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageHandler;
import org.geysermc.geyser.impl.IdentifierImpl;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundKeepAlivePacket;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.concurrent.atomic.AtomicInteger;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PacketInterceptionTest {

    @Test
    void bedrockPacketInvokesEachMatchingChannelOnce() {
        mockContext(context -> {
            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));

            AtomicInteger first = register(network, bedrockChannel("first"), null, MessageHandler.State.UNHANDLED);
            AtomicInteger second = register(network, bedrockChannel("second"), null, MessageHandler.State.UNHANDLED);
            AtomicInteger java = register(network, new PacketChannelImpl(id("java"), true, AnimatePacket.class), ProtocolState.GAME, MessageHandler.State.UNHANDLED);

            assertTrue(network.handleBedrockPacket(new AnimatePacket(), MessageDirection.SERVERBOUND));
            assertEquals(1, first.get());
            assertEquals(1, second.get());
            assertEquals(0, java.get(), "Java packet channels must not see Bedrock packets");
        });
    }

    @Test
    void handledBedrockPacketIsNotForwarded() {
        mockContext(context -> {
            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));

            AtomicInteger first = register(network, bedrockChannel("first"), null, MessageHandler.State.HANDLED);
            AtomicInteger second = register(network, bedrockChannel("second"), null, MessageHandler.State.UNHANDLED);

            assertFalse(network.handleBedrockPacket(new AnimatePacket(), MessageDirection.SERVERBOUND));
            assertEquals(1, first.get());
            assertEquals(0, second.get(), "Channels after a HANDLED result should not run");
        });
    }

    @Test
    void javaPacketInvokesMatchingChannelInState() {
        mockContext(context -> {
            GeyserSession session = Mockito.mock(GeyserSession.class, Mockito.RETURNS_DEEP_STUBS);
            Mockito.when(session.getDownstream().getSession().getPacketProtocol().getOutboundState())
                    .thenReturn(org.geysermc.mcprotocollib.protocol.data.ProtocolState.GAME);
            GeyserNetwork network = new GeyserNetwork(session);

            AtomicInteger game = register(network, new PacketChannelImpl(id("game"), true, ServerboundKeepAlivePacket.class), ProtocolState.GAME, MessageHandler.State.UNHANDLED);
            AtomicInteger config = register(network, new PacketChannelImpl(id("config"), true, ServerboundKeepAlivePacket.class), ProtocolState.CONFIGURATION, MessageHandler.State.UNHANDLED);
            AtomicInteger bedrock = register(network, new PacketChannelImpl(id("bedrock"), false, ServerboundKeepAlivePacket.class), null, MessageHandler.State.UNHANDLED);

            assertTrue(network.handleJavaPacket(new ServerboundKeepAlivePacket(1L), MessageDirection.SERVERBOUND));
            assertEquals(1, game.get());
            assertEquals(0, config.get(), "Handlers for another protocol state must not run");
            assertEquals(0, bedrock.get(), "Bedrock packet channels must not see Java packets");
        });
    }

    @Test
    void packetChannelEqualityAccountsForEditionAndPacketId() {
        assertNotEquals(new PacketChannelImpl(id("a"), true, AnimatePacket.class), new PacketChannelImpl(id("a"), false, AnimatePacket.class));
        assertNotEquals(new RawPacketChannelImpl(id("a"), false, 1, Message.Packet.class), new RawPacketChannelImpl(id("a"), false, 2, Message.Packet.class));
        assertEquals(new RawPacketChannelImpl(id("a"), false, 1, Message.Packet.class), new RawPacketChannelImpl(id("a"), false, 1, Message.Packet.class));
    }

    private static PacketChannelImpl bedrockChannel(String name) {
        return new PacketChannelImpl(id(name), false, AnimatePacket.class);
    }

    private static IdentifierImpl id(String name) {
        return new IdentifierImpl(Key.key("geyser_test", name));
    }

    private static AtomicInteger register(GeyserNetwork network, PacketChannelImpl channel, ProtocolState state, MessageHandler.State result) {
        AtomicInteger count = new AtomicInteger();
        NetworkDefinitionBuilder<Message<MessageBuffer>> builder = new NetworkDefinitionBuilder<>(registration -> network.onRegister(channel, buffer -> null, registration));
        if (state != null) {
            builder.protocolState(state);
        }

        builder.serverbound(message -> {
            count.incrementAndGet();
            return result;
        }).register();
        return count;
    }
}
