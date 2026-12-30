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

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.cloudburstmc.protocol.bedrock.packet.ScriptMessagePacket;
import org.cloudburstmc.protocol.bedrock.packet.UnknownPacket;
import org.cloudburstmc.protocol.common.util.VarInts;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.api.network.ClientProtocol;
import org.geysermc.geyser.api.network.MessageDirection;
import org.geysermc.geyser.api.network.NetworkRegistrationException;
import org.geysermc.geyser.api.network.message.DataType;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageHandler;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.network.GeyserNetwork;
import org.geysermc.geyser.network.bedrock.IllegalPacketException;
import org.geysermc.geyser.network.client.message.ChatMessage;
import org.geysermc.geyser.network.client.message.CommandSuggestionsMessage;
import org.geysermc.geyser.network.client.message.CommandSuggestionsMessage.Suggestion;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundCommandSuggestionPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClientProtocolTest {

    @Test
    void messageIsEncodedLikeInTheProposal() {
        run((context, network) -> {
            network.send(GeyserClientProtocol.PROTOCOL, new CommandSuggestionsMessage(7, 6, 2,
                List.of(new Suggestion("Tim203", Optional.empty()), new Suggestion("Tim", Optional.of("Online")))));

            UnknownPacket packet = assertInstanceOf(UnknownPacket.class, context.nextPacket());
            assertEquals(0x3FF, packet.getPacketId());
            assertEquals("000407060202" + "0654696d32303300" + "0354696d01064f6e6c696e65", ByteBufUtil.hexDump(packet.getPayload()));
        });
    }

    @Test
    void namespacesAreNumberedAlphabetically() {
        GeyserMockContext.mockSession(context -> {
            GeyserNetwork network = identify(context, "zeta:a", "flarial:b", "geyser:glowing", "flarial:a");
            network.startClientProtocol(1);

            ScriptMessagePacket packet = assertInstanceOf(ScriptMessagePacket.class, context.nextPacket());
            assertEquals("geyser:hello", packet.getChannel());
            assertEquals("{\"protocol\":1,\"namespaces\":{\"geyser\":0,\"flarial\":1,\"zeta\":2}}", packet.getMessage());
        });
    }

    @Test
    void replyIsParsed() {
        GeyserMockContext.mockContext(() -> {
            GeyserClientData client = GeyserClientData.fromJson("""
                {"protocol": 3, "name": "Flarial", "version": "2.0.0", "capabilities": {"geyser:glowing": 2}, "diagnostics": {"platform": "windows"}, "future": []}""");

            assertTrue(client.isIdentified());
            assertEquals(3, client.protocol());
            assertEquals(Map.of("platform", "windows"), client.diagnostics());
            assertTrue(client.supports(ClientCapability.GLOWING), "A newer version includes the older ones");
            assertFalse(client.supports(new ClientCapabilityImpl(Identifier.of("geyser", "glowing"), 3)));
            assertFalse(client.supports(ClientCapability.MOB_EFFECTS));
        });
    }

    @Test
    void invalidRepliesAreIllegal() {
        GeyserMockContext.mockContext(() -> {
            for (String json : List.of("", "[]", "{", "{}", "{\"protocol\":1,\"name\":\"a\",\"version\":\"1\"}",
                "{\"protocol\":1,\"name\":\"a\",\"version\":\"1\",\"capabilities\":{\"a:b\":0}}",
                "{\"protocol\":1,\"name\":null,\"version\":\"1\",\"capabilities\":{}}")) {
                assertThrows(IllegalPacketException.class, () -> GeyserClientData.fromJson(json), json);
            }
        });
    }

    @Test
    void messagesWithoutNamespaceAreNotSent() {
        run((context, network) -> {
            network.send(ClientProtocol.builder("other").message(0, TestMessage.class).build(), new TestMessage("a"));
            assertNull(context.nextPacket());
        });
    }

    @Test
    void messagesMustBePartOfTheProtocol() {
        run((context, network) -> {
            ClientProtocol protocol = ClientProtocol.builder("test").build();
            assertThrows(IllegalArgumentException.class, () -> network.send(protocol, new TestMessage("a")));
            assertThrows(IllegalArgumentException.class, () -> network.defineClientMessage(protocol, TestMessage.class));
        });
    }

    @Test
    void duplicateMessagesAreRejected() {
        GeyserMockContext.mockContext(() -> {
            assertThrows(IllegalArgumentException.class, () -> ClientProtocol.builder("test").message(0, TestMessage.class).message(0, OtherMessage.class));
            assertThrows(IllegalArgumentException.class, () -> ClientProtocol.builder("test").message(0, TestMessage.class).message(1, TestMessage.class).build());
        });
    }

    @Test
    void handlersNeedAFactory() {
        run((context, network) -> {
            ClientProtocol protocol = ClientProtocol.builder("test").message(0, TestMessage.class).build();
            assertThrows(NetworkRegistrationException.class, () -> network.defineClientMessage(protocol, TestMessage.class));
        });
    }

    @Test
    void handlersOfOneMessageShareAPipeline() {
        run((context, network) -> {
            List<String> received = new ArrayList<>();
            network.defineClientMessage(testProtocol(), TestMessage.class)
                .bidirectional((message, direction) -> {
                    received.add(direction + " " + message.text());
                    return MessageHandler.State.UNHANDLED;
                })
                .pipeline(pipeline -> pipeline.after("changer"))
                .register();
            ClientProtocol other = ClientProtocol.builder("test").message(5, OtherMessage.class, buffer -> new OtherMessage(buffer.read(DataType.STRING))).build();
            network.defineClientMessage(other, OtherMessage.class)
                .bidirectional((message, direction) -> {
                    message.text += "!";
                    return MessageHandler.State.MODIFIED;
                })
                .pipeline(pipeline -> pipeline.tag("changer"))
                .register();

            network.handleClientMessage(message(1, 5, "a"));
            network.send(testProtocol(), new TestMessage("b"));

            assertEquals(List.of(MessageDirection.SERVERBOUND + " a!", MessageDirection.CLIENTBOUND + " b!"), received);
            assertEquals("0105" + "026221", ByteBufUtil.hexDump(((UnknownPacket) context.nextPacket()).getPayload()));
        });
    }

    @Test
    void geyserMessagesCanBeListenedTo() {
        run((context, network) -> {
            ClientProtocol geyser = ClientProtocol.builder("geyser").message(0, TestMessage.class, TestMessage::new).build();
            network.defineClientMessage(geyser, TestMessage.class)
                .clientbound(message -> message.text().equals("secret") ? MessageHandler.State.HANDLED : MessageHandler.State.UNHANDLED)
                .register();

            network.send(GeyserClientProtocol.PROTOCOL, new ChatMessage("secret", ""));
            assertNull(context.nextPacket());
            network.send(GeyserClientProtocol.PROTOCOL, new ChatMessage("public", ""));
            assertInstanceOf(UnknownPacket.class, context.nextPacket());
        });
    }

    @Test
    void unknownMessagesAreIgnored() {
        run((context, network) -> {
            assertDoesNotThrow(() -> network.handleClientMessage(message(9, 0, "")));
            assertDoesNotThrow(() -> network.handleClientMessage(message(-1, 0, "")));
            assertDoesNotThrow(() -> network.handleClientMessage(message(1, 99, "")));
            // Only sent by Geyser, so it can't be read
            assertDoesNotThrow(() -> network.handleClientMessage(message(0, 0, "")));
        });
    }

    @Test
    void malformedMessagesAreIllegal() {
        run((context, network) -> {
            network.defineClientMessage(testProtocol(), TestMessage.class).serverbound(message -> MessageHandler.State.UNHANDLED).register();
            assertThrows(IllegalPacketException.class, () -> network.handleClientMessage(Unpooled.wrappedBuffer(new byte[]{1, 5, 10, 'a'})));
            assertThrows(IllegalPacketException.class, () -> network.handleClientMessage(message(1, 5, "a".repeat(32 * 1024))));
        });
    }

    @Test
    void javaServerCannotSendClientMessages() {
        run((context, network) -> {
            List<String> received = new ArrayList<>();
            network.defineClientMessage(testProtocol(), TestMessage.class)
                .bidirectional((message, direction) -> {
                    received.add(message.text());
                    return MessageHandler.State.UNHANDLED;
                })
                .register();

            String identifier = ((ClientProtocolImpl) testProtocol()).channel(TestMessage.class).identifier().toString();
            network.handleCustomPayload(identifier, new byte[]{1, 'a'});
            assertEquals(List.of(), received);
            assertTrue(network.registeredChannels().stream().allMatch(channel -> channel.isPacket()));
        });
    }

    @Test
    void decoderOnlyTakesClientMessages() {
        run((context, network) -> {
            network.defineClientMessage(testProtocol(), TestMessage.class).serverbound(message -> MessageHandler.State.UNHANDLED).register();
            EmbeddedChannel channel = new EmbeddedChannel(new ClientProtocolDecoder(context.session()));

            ByteBuf other = Unpooled.wrappedBuffer(new byte[]{9, 1, 2});
            channel.writeInbound(other, Unpooled.wrappedBuffer(new byte[]{(byte) 0xFF, 7}, new byte[]{1, 5, 1, 'a'}));
            ByteBuf read = channel.readInbound();
            assertEquals("090102", ByteBufUtil.hexDump(read));
            read.release();
            assertNull(channel.readInbound());
            assertEquals(0, other.refCnt());
        });
    }

    @Test
    void suggestionRequestIsSentToTheJavaServer() {
        run((context, network) -> {
            ByteBuf buffer = Unpooled.wrappedBuffer(new byte[]{0, 3, 7, 3, '/', 'm', 'e'});
            network.handleClientMessage(buffer);
            verify(context.session()).setSuggestionRequestId(7);
            verify(context.session()).sendDownstreamGamePacket(new ServerboundCommandSuggestionPacket(7, "/me"));
        });
    }

    @Test
    void messagesNeedTheirCapability() {
        GeyserMockContext.mockSession(context -> {
            GeyserNetwork network = identify(context, "geyser:glowing");
            network.startClientProtocol(1);
            network.handleClientMessage(Unpooled.wrappedBuffer(new byte[]{0, 3, 7, 3, '/', 'm', 'e'}));
            verify(context.session(), never()).sendDownstreamGamePacket(any());
        });
    }

    private static void run(BiConsumer<GeyserMockContext, GeyserNetwork> test) {
        GeyserMockContext.mockSession(context -> {
            GeyserNetwork network = identify(context, "geyser:command_suggestions", "test:example");
            network.startClientProtocol(1);
            context.nextPacket();
            test.accept(context, network);
        });
    }

    private static GeyserNetwork identify(GeyserMockContext context, String... capabilities) {
        GeyserSession session = context.session();
        Set<ClientCapability> supported = new HashSet<>();
        for (String capability : capabilities) {
            supported.add(new ClientCapabilityImpl(Identifier.of(capability), 1));
        }
        when(session.client()).thenReturn(new GeyserClientData(1, "Test", "1", supported, Map.of()));
        doAnswer(invocation -> {
            invocation.getArgument(0, Runnable.class).run();
            return null;
        }).when(session).ensureInEventLoop(any());

        GeyserNetwork network = new GeyserNetwork(session);
        when(session.getNetwork()).thenReturn(network);
        return network;
    }

    private static ClientProtocol testProtocol() {
        return ClientProtocol.builder("test").message(5, TestMessage.class, TestMessage::new).build();
    }

    private static ByteBuf message(int namespace, int id, String text) {
        ByteBuf buffer = Unpooled.buffer();
        VarInts.writeUnsignedInt(buffer, namespace);
        VarInts.writeUnsignedInt(buffer, id);
        VarInts.writeUnsignedInt(buffer, text.length());
        return buffer.writeBytes(text.getBytes());
    }

    private record TestMessage(String text) implements Message.Simple {
        private TestMessage(MessageBuffer buffer) {
            this(buffer.read(DataType.STRING));
        }

        @Override
        public void encode(MessageBuffer buffer) {
            buffer.write(DataType.STRING, this.text);
        }
    }

    private static class OtherMessage implements Message.Simple {
        private String text;

        private OtherMessage(String text) {
            this.text = text;
        }

        @Override
        public void encode(MessageBuffer buffer) {
            buffer.write(DataType.STRING, this.text);
        }
    }
}
