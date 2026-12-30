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

package org.geysermc.geyser.network.bedrock;

import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ScriptMessagePacket;
import org.cloudburstmc.protocol.bedrock.packet.UnknownPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.network.GeyserNetwork;
import org.geysermc.geyser.network.client.ClientProtocolDecoder;
import org.geysermc.geyser.network.client.GeyserClientData;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.text.GeyserLocale;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClientHandshakeTest {
    private static final String REPLY = "{\"protocol\":%d,\"name\":\"Test\",\"version\":\"1\",\"capabilities\":{\"geyser:glowing\":1}}";

    @Test
    void replyStartsTheProtocol() {
        run(connection -> {
            connection.reply(1);
            assertEquals("Test", connection.session.client().name());
            assertNotNull(connection.channel.pipeline().get(ClientProtocolDecoder.NAME));
            assertEquals(ClientProtocolDecoder.NAME, connection.channel.pipeline().names().getFirst());
            verify(connection.network).startClientProtocol(1);
        });
    }

    @Test
    void newerClientUsesTheVersionOfGeyser() {
        run(connection -> {
            connection.reply(5);
            verify(connection.network).startClientProtocol(1);
        });
    }

    @Test
    void unsupportedVersionIsVanilla() {
        run(connection -> {
            connection.reply(0);
            connection.assertVanilla();
        });
    }

    @Test
    void lateReplyIsIgnored() {
        run(connection -> {
            ResourcePackClientResponsePacket packet = new ResourcePackClientResponsePacket();
            packet.setStatus(ResourcePackClientResponsePacket.Status.COMPLETED);
            try (MockedStatic<GeyserLocale> ignored = mockStatic(GeyserLocale.class)) {
                connection.handle(packet);
            }
            connection.reply(1);
            connection.assertVanilla();
        });
    }

    @Test
    void secondReplyIsIgnored() {
        run(connection -> {
            connection.reply(1);
            connection.reply(1);
            verify(connection.network).startClientProtocol(1);
        });
    }

    @Test
    void otherScriptMessagesAreIllegal() {
        run(connection -> assertThrows(IllegalPacketException.class, () -> connection.handle(scriptMessage("other:channel", ""))));
    }

    @Test
    void protocolOfAnotherServerIsTurnedOffOnce() {
        run(connection -> {
            for (int i = 0; i < 3; i++) {
                UnknownPacket packet = new UnknownPacket();
                packet.setPacketId(ClientProtocolDecoder.PACKET_ID);
                connection.handle(packet);
            }

            ArgumentCaptor<BedrockPacket> sent = ArgumentCaptor.forClass(BedrockPacket.class);
            verify(connection.session).sendUpstreamPacket(sent.capture());
            assertEquals(scriptMessage("geyser:hello", "{\"protocol\":1,\"namespaces\":{}}"), sent.getValue());
        });
    }

    private static void run(Consumer<Connection> test) {
        mockContext(() -> test.accept(new Connection()));
    }

    private static ScriptMessagePacket scriptMessage(String channel, String message) {
        ScriptMessagePacket packet = new ScriptMessagePacket();
        packet.setChannel(channel);
        packet.setMessage(message);
        return packet;
    }

    private static class Connection {
        private final EmbeddedChannel channel = new EmbeddedChannel();
        private final GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        private final GeyserNetwork network = mock(GeyserNetwork.class);
        private final UpstreamPacketHandler handler;
        private GeyserClientData client = GeyserClientData.VANILLA;

        private Connection() {
            channel.pipeline().addLast(BedrockPacketCodec.NAME, new ChannelInboundHandlerAdapter());
            when(session.getUpstream().getSession().getPeer().getChannel()).thenReturn(channel);
            when(session.getNetwork()).thenReturn(network);
            when(network.handleBedrockPacket(any(), any())).thenAnswer(call -> call.getArgument(0));
            when(session.client()).thenAnswer(call -> client);
            doAnswer(call -> {
                client = call.getArgument(0);
                return session;
            }).when(session).client(any());
            handler = new UpstreamPacketHandler(mock(GeyserImpl.class, RETURNS_DEEP_STUBS), session);
        }

        private void handle(BedrockPacket packet) {
            handler.handlePacket(packet);
        }

        private void reply(int protocol) {
            handle(scriptMessage("geyser:hello", REPLY.formatted(protocol)));
        }

        private void assertVanilla() {
            assertEquals(GeyserClientData.VANILLA, client);
            assertNull(channel.pipeline().get(ClientProtocolDecoder.NAME));
            verify(network, never()).startClientProtocol(anyInt());
        }
    }
}
