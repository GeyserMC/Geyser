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
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityMotionPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetTimePacket;
import org.cloudburstmc.protocol.bedrock.packet.UnknownPacket;
import org.cloudburstmc.protocol.common.util.VarInts;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.event.bedrock.SessionDefineNetworkChannelsEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.network.MessageDirection;
import org.geysermc.geyser.api.network.PacketChannel;
import org.geysermc.geyser.api.network.ProtocolState;
import org.geysermc.geyser.api.network.message.DataType;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageHandler;
import org.geysermc.geyser.event.GeyserEventBus;
import org.geysermc.geyser.impl.IdentifierImpl;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.network.packet.PacketRegistry;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundKeepAlivePacket;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class PacketInterceptionTest {

    @Test
    void bedrockPacketInvokesEachMatchingChannelOnce() {
        mockContext(context -> {
            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));

            AtomicInteger first = register(network, bedrockChannel("first"), MessageHandler.State.UNHANDLED);
            AtomicInteger second = register(network, bedrockChannel("second"), MessageHandler.State.UNHANDLED);
            AtomicInteger java = register(network, new PacketChannelImpl(id("java"), true, AnimatePacket.class));

            assertNotNull(network.handleBedrockPacket(new AnimatePacket(), MessageDirection.SERVERBOUND));
            assertEquals(1, first.get());
            assertEquals(1, second.get());
            assertEquals(0, java.get(), "Java packet channels must not see Bedrock packets");
        });
    }

    @Test
    void handledBedrockPacketIsNotForwarded() {
        mockContext(context -> {
            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));

            AtomicInteger first = register(network, bedrockChannel("first"), MessageHandler.State.HANDLED);
            AtomicInteger second = register(network, bedrockChannel("second"), MessageHandler.State.UNHANDLED);

            assertNull(network.handleBedrockPacket(new AnimatePacket(), MessageDirection.SERVERBOUND));
            assertEquals(1, first.get());
            assertEquals(0, second.get(), "Channels after a HANDLED result should not run");
        });
    }

    @Test
    void typedJavaPacketMatchesWithoutProtocolState() {
        mockContext(context -> {
            GeyserNetwork network = new GeyserNetwork(gameStateSession());

            AtomicInteger java = register(network, new PacketChannelImpl(id("java"), true, ServerboundKeepAlivePacket.class));
            AtomicInteger bedrock = register(network, new PacketChannelImpl(id("bedrock"), false, ServerboundKeepAlivePacket.class));

            assertNotNull(network.handleJavaPacket(new ServerboundKeepAlivePacket(1L), MessageDirection.SERVERBOUND));
            assertEquals(1, java.get());
            assertEquals(0, bedrock.get(), "Bedrock packet channels must not see Java packets");
        });
    }

    @Test
    void rawJavaPacketOnlyMatchesInItsProtocolState() {
        mockContext(context -> {
            // Deep stubs report packet ID 0 for every class, so both raw channels match by ID alone
            GeyserNetwork network = new GeyserNetwork(gameStateSession());

            AtomicInteger game = register(network, new RawPacketChannelImpl(id("game"), true, ProtocolState.GAME, 0, Message.Packet.class));
            AtomicInteger config = register(network, new RawPacketChannelImpl(id("config"), true, ProtocolState.CONFIGURATION, 0, Message.Packet.class));

            assertNotNull(network.handleJavaPacket(new ServerboundKeepAlivePacket(1L), MessageDirection.SERVERBOUND));
            assertEquals(1, game.get());
            assertEquals(0, config.get(), "Raw channels for another protocol state must not run");
        });
    }

    @Test
    void extensionsShareOnePipelineAndAnchorAcrossIt() {
        mockContext(context -> {
            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));
            List<String> order = new ArrayList<>();

            // y registers first, anchored after x's handler, which isn't registered yet
            String yName = new NetworkDefinitionBuilder<Message<MessageBuffer>>(registration -> network.onRegister(extensionChannel("y"), buffer -> null, registration))
                    .serverbound(message -> {
                        order.add("y");
                        return MessageHandler.State.UNHANDLED;
                    })
                    .pipeline(pipeline -> pipeline.after("x:audit"))
                    .register().name();
            String xName = new NetworkDefinitionBuilder<Message<MessageBuffer>>(registration -> network.onRegister(extensionChannel("x"), buffer -> null, registration))
                    .serverbound(message -> {
                        order.add("x");
                        return MessageHandler.State.UNHANDLED;
                    })
                    .pipeline(pipeline -> pipeline.tag("audit"))
                    .register().name();

            assertNotNull(network.handleBedrockPacket(new AnimatePacket(), MessageDirection.SERVERBOUND));
            assertEquals(List.of("x", "y"), order);
            assertEquals("x:audit", xName);
            assertEquals("y:AnimatePacket#0", yName);
        });
    }

    @Test
    void modifiedRawBedrockPacketIsForwarded() {
        mockContext(context -> {
            GeyserSession session = Mockito.mock(GeyserSession.class, Mockito.RETURNS_DEEP_STUBS);
            BedrockCodec codec = GameProtocol.getBedrockCodec(GameProtocol.DEFAULT_BEDROCK_PROTOCOL);
            BedrockCodecHelper helper = codec.createHelper();
            Mockito.when(session.getUpstream().getSession().getCodec()).thenReturn(codec);
            Mockito.when(session.getUpstream().getCodecHelper()).thenReturn(helper);
            GeyserNetwork network = new GeyserNetwork(session);

            int packetId = codec.getPacketDefinition(SetTimePacket.class).getId();
            registerChange(network, new RawPacketChannelImpl(id("raw"), false, null, packetId, Message.Packet.class), DataType.VAR_INT, value -> value + 1);
            registerChange(network, new RawPacketChannelImpl(id("raw"), false, null, packetId, Message.Packet.class), DataType.VAR_INT, value -> value * 10);

            SetTimePacket packet = new SetTimePacket();
            packet.setTime(5);
            assertEquals(60, ((SetTimePacket) network.handleBedrockPacket(packet, MessageDirection.SERVERBOUND)).getTime());

            UnknownPacket sent = (UnknownPacket) network.handleBedrockPacket(packet, MessageDirection.CLIENTBOUND);
            assertEquals(packetId, sent.getPacketId());
            assertEquals(60, VarInts.readInt(sent.getPayload()));
        });
    }

    @Test
    void rawPacketThatGeyserCannotReadIsSent() {
        mockContext(context -> {
            GeyserSession session = Mockito.mock(GeyserSession.class, Mockito.RETURNS_DEEP_STUBS);
            BedrockCodec codec = GameProtocol.getBedrockCodec(GameProtocol.DEFAULT_BEDROCK_PROTOCOL);
            Mockito.when(session.getUpstream().getSession().getCodec()).thenReturn(codec);
            GeyserNetwork network = new GeyserNetwork(session);

            int packetId = codec.getPacketDefinition(SetEntityMotionPacket.class).getId();
            Message.Packet message = buffer -> buffer.write(DataType.VAR_INT, 5);
            network.send(new RawPacketChannelImpl(id("raw"), false, null, packetId, Message.Packet.class), message, MessageDirection.CLIENTBOUND);

            ArgumentCaptor<UnknownPacket> sent = ArgumentCaptor.forClass(UnknownPacket.class);
            Mockito.verify(session).sendUpstreamPacket(sent.capture());
            assertEquals(packetId, sent.getValue().getPacketId());
            assertEquals(5, VarInts.readInt(sent.getValue().getPayload()));
        });
    }

    @Test
    void modifiedRawJavaPacketIsForwarded() {
        mockContext(context -> {
            GeyserSession session = gameStateSession();
            PacketRegistry packets = MinecraftCodec.CODEC.getCodec(org.geysermc.mcprotocollib.protocol.data.ProtocolState.GAME);
            Mockito.when(session.getDownstream().getSession().getPacketProtocol().getOutboundPacketRegistry()).thenReturn(packets);
            GeyserNetwork network = new GeyserNetwork(session);

            int packetId = packets.getServerboundId(ServerboundKeepAlivePacket.class);
            registerChange(network, new RawPacketChannelImpl(id("raw"), true, ProtocolState.GAME, packetId, Message.Packet.class), DataType.LONG, value -> value + 1);

            assertEquals(new ServerboundKeepAlivePacket(6L), network.handleJavaPacket(new ServerboundKeepAlivePacket(5L), MessageDirection.SERVERBOUND));
        });
    }

    @Test
    void replacedPacketGoesToTheNextHandlers() {
        mockContext(context -> {
            GeyserImpl geyser = GeyserImpl.getInstance();
            Mockito.doCallRealMethod().when(geyser).provider(Mockito.eq(Message.PacketWrapped.class), Mockito.any(Object.class));
            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));

            PacketChannelImpl keepAlive = new PacketChannelImpl(id("java"), true, ServerboundKeepAlivePacket.class);
            registerReplacement(network, keepAlive, (ServerboundKeepAlivePacket packet) -> new ServerboundKeepAlivePacket(packet.getPingId() + 1));
            registerReplacement(network, keepAlive, (ServerboundKeepAlivePacket packet) -> new ServerboundKeepAlivePacket(packet.getPingId() * 10));
            assertEquals(new ServerboundKeepAlivePacket(60L), network.handleJavaPacket(new ServerboundKeepAlivePacket(5L), MessageDirection.SERVERBOUND));

            SetTimePacket replacement = new SetTimePacket();
            registerReplacement(network, new PacketChannelImpl(id("all"), false, BedrockPacket.class), packet -> replacement);
            AtomicInteger old = register(network, bedrockChannel("old"));
            AtomicInteger next = register(network, new PacketChannelImpl(id("next"), false, SetTimePacket.class));
            assertSame(replacement, network.handleBedrockPacket(new AnimatePacket(), MessageDirection.SERVERBOUND));
            assertEquals(0, old.get(), "The replaced packet must not go on");
            assertEquals(1, next.get());
        });
    }

    @Test
    void typedChannelNeedsNoMessageFactory() {
        mockContext(context -> {
            GeyserImpl geyser = GeyserImpl.getInstance();
            Mockito.doCallRealMethod().when(geyser).provider(Mockito.eq(Message.PacketWrapped.class), Mockito.any(Object.class));
            Mockito.doCallRealMethod().when(geyser).provider(Mockito.eq(PacketChannel.class), Mockito.any(), Mockito.any(), Mockito.any());
            Extension extension = Mockito.mock(Extension.class, Mockito.RETURNS_DEEP_STUBS);
            Mockito.when(extension.description().id()).thenReturn("test");

            GeyserEventBus eventBus = Mockito.mock(GeyserEventBus.class);
            Mockito.when(geyser.getEventBus()).thenReturn(eventBus);
            Mockito.when(eventBus.fire(Mockito.any())).then(invocation -> {
                SessionDefineNetworkChannelsEvent event = invocation.getArgument(0);
                event.define(PacketChannel.java(extension, ServerboundKeepAlivePacket.class))
                        .serverbound(message -> message.replace(message.packet().withPingId(6L)))
                        .register();
                return null;
            });

            GeyserNetwork network = new GeyserNetwork(context.mock(GeyserSession.class));
            network.defineNetworkChannels(SessionDefineNetworkChannelsEvent.State.LOGGED_IN);
            assertEquals(new ServerboundKeepAlivePacket(6L), network.handleJavaPacket(new ServerboundKeepAlivePacket(5L), MessageDirection.SERVERBOUND));
        });
    }

    @Test
    void packetChannelEqualityAccountsForEditionAndPacketId() {
        assertNotEquals(new PacketChannelImpl(id("a"), true, AnimatePacket.class), new PacketChannelImpl(id("a"), false, AnimatePacket.class));
        assertNotEquals(new RawPacketChannelImpl(id("a"), false, null, 1, Message.Packet.class), new RawPacketChannelImpl(id("a"), false, null, 2, Message.Packet.class));
        assertNotEquals(new RawPacketChannelImpl(id("a"), true, ProtocolState.GAME, 1, Message.Packet.class), new RawPacketChannelImpl(id("a"), true, ProtocolState.CONFIGURATION, 1, Message.Packet.class));
        assertEquals(new RawPacketChannelImpl(id("a"), false, null, 1, Message.Packet.class), new RawPacketChannelImpl(id("a"), false, null, 1, Message.Packet.class));
    }

    // What PacketChannel.bedrock(extension, AnimatePacket.class) builds; the namespace stands in for the extension
    private static PacketChannelImpl extensionChannel(String extensionId) {
        return new PacketChannelImpl(new IdentifierImpl(Key.key(extensionId, "bedrock_packet")), false, AnimatePacket.class);
    }

    private static PacketChannelImpl bedrockChannel(String name) {
        return new PacketChannelImpl(id(name), false, AnimatePacket.class);
    }

    private static IdentifierImpl id(String name) {
        return new IdentifierImpl(Key.key("geyser_test", name));
    }

    private static GeyserSession gameStateSession() {
        GeyserSession session = Mockito.mock(GeyserSession.class, Mockito.RETURNS_DEEP_STUBS);
        Mockito.when(session.getDownstream().getSession().getPacketProtocol().getOutboundState())
                .thenReturn(org.geysermc.mcprotocollib.protocol.data.ProtocolState.GAME);
        return session;
    }

    private static <P> void registerReplacement(GeyserNetwork network, PacketChannelImpl channel, UnaryOperator<P> change) {
        new NetworkDefinitionBuilder<Message.PacketWrapped<MessageBuffer, P>>(registration -> network.onRegister(channel, buffer -> null, registration))
                .bidirectional((message, direction) -> message.replace(change.apply(message.packet())))
                .register();
    }

    private static <T> void registerChange(GeyserNetwork network, RawPacketChannelImpl channel, DataType<T> type, UnaryOperator<T> change) {
        new NetworkDefinitionBuilder<Message.Packet>(registration -> network.onRegister(channel, buffer -> {
            T value = buffer.read(type);
            return out -> out.write(type, change.apply(value));
        }, registration)).bidirectional((message, direction) -> MessageHandler.State.MODIFIED).register();
    }

    private static AtomicInteger register(GeyserNetwork network, PacketChannelImpl channel) {
        return register(network, channel, MessageHandler.State.UNHANDLED);
    }

    private static AtomicInteger register(GeyserNetwork network, PacketChannelImpl channel, MessageHandler.State result) {
        AtomicInteger count = new AtomicInteger();
        new NetworkDefinitionBuilder<Message<MessageBuffer>>(registration -> network.onRegister(channel, buffer -> (Message.Packet) out -> {}, registration))
                .serverbound(message -> {
                    count.incrementAndGet();
                    return result;
                })
                .register();
        return count;
    }
}
