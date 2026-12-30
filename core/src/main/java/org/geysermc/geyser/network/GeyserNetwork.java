/*
 * Copyright (c) 2025-2026 GeyserMC. http://geysermc.org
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

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.kyori.adventure.key.Key;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketDefinition;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.UnknownPacket;
import org.cloudburstmc.protocol.common.util.VarInts;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.extension.GeyserExtensionClassLoader;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.api.event.bedrock.SessionDefineNetworkChannelsEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.network.ClientProtocol;
import org.geysermc.geyser.api.network.JavaState;
import org.geysermc.geyser.api.network.MessageDirection;
import org.geysermc.geyser.api.network.MessageFlag;
import org.geysermc.geyser.api.network.Network;
import org.geysermc.geyser.api.network.NetworkApiException;
import org.geysermc.geyser.api.network.NetworkChannel;
import org.geysermc.geyser.api.network.NetworkDispatchException;
import org.geysermc.geyser.api.network.NetworkRegistrationException;
import org.geysermc.geyser.api.network.PacketChannel;
import org.geysermc.geyser.api.network.PacketFlag;
import org.geysermc.geyser.api.network.RawPacketChannel;
import org.geysermc.geyser.api.network.ProtocolState;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageCodec;
import org.geysermc.geyser.api.network.message.MessageFactory;
import org.geysermc.geyser.api.network.message.MessageHandler;
import org.geysermc.geyser.network.bedrock.IllegalPacketException;
import org.geysermc.geyser.network.client.ClientHandshake;
import org.geysermc.geyser.network.client.ClientMessageChannel;
import org.geysermc.geyser.network.client.ClientMessageHandler;
import org.geysermc.geyser.network.client.ClientProtocolDecoder;
import org.geysermc.geyser.network.client.ClientProtocolImpl;
import org.geysermc.geyser.network.client.GeyserClientProtocol;
import org.geysermc.geyser.network.message.BedrockPacketMessage;
import org.geysermc.geyser.network.message.ByteBufCodec;
import org.geysermc.geyser.network.message.ByteBufMessageBuffer;
import org.geysermc.geyser.network.message.JavaPacketMessage;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundCustomPayloadPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.VisibleForTesting;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Function;

public class GeyserNetwork implements Network {
    private static final int MAX_CLIENT_MESSAGE_SIZE = 32 * 1024;

    private final GeyserSession session;
    private final GeyserJavaState javaState;

    // Registered from several threads (transport, auth, tick loop) and read on every packet
    private final Map<NetworkChannel, List<MessageDefinition<?, ?>>> definitions = new ConcurrentHashMap<>();
    private final List<PacketChannelImpl> packetChannels = new CopyOnWriteArrayList<>();
    private final Map<PipelineKey, List<MessageDefinition<?, ?>>> orderCache = new ConcurrentHashMap<>();
    private final Map<ClientMessageKey, ClientMessageChannel> clientChannels = new ConcurrentHashMap<>();
    private final Set<String> reportedAnchors = ConcurrentHashMap.newKeySet();

    /**
     * The namespaces of a custom client by their number, or empty for a vanilla client
     */
    private volatile List<String> clientNamespaces = List.of();

    public GeyserNetwork(GeyserSession session) {
        this.session = session;
        this.javaState = new GeyserJavaState(session);
    }

    public void defineNetworkChannels(SessionDefineNetworkChannelsEvent.@NonNull State state) {
        SessionDefineNetworkChannelsEvent event = new SessionDefineNetworkChannelsEvent(session, state) {

            @Override
            public <M extends Message<MessageBuffer>> Builder.@NonNull Initial<M> define(@NonNull NetworkChannel channel, @NonNull MessageFactory<MessageBuffer, M> messageFactory) {
                return new NetworkDefinitionBuilder<>(registration -> onRegister(channel, messageFactory, registration));
            }

            @Override
            public <P> Builder.@NonNull Initial<Message.PacketWrapped<MessageBuffer, P>> define(@NonNull PacketChannel<P> channel) {
                return this.define(channel, buffer -> {
                    throw new UnsupportedOperationException("Typed packet channels are not decoded from a buffer");
                });
            }

            @Override
            public <T extends MessageBuffer, M extends Message<T>> Builder.@NonNull Initial<M> define(@NonNull NetworkChannel channel, @NonNull MessageCodec<T> codec, @NonNull MessageFactory<T, M> messageFactory) {
                return new NetworkDefinitionBuilder<>(registration -> onRegister(channel, codec, messageFactory, registration));
            }

            @Override
            public <M extends Message.Simple> Builder.@NonNull Initial<M> define(@NonNull ClientProtocol protocol, @NonNull Class<M> messageType) {
                return defineClientMessage(protocol, messageType);
            }
        };

        GeyserImpl.getInstance().getEventBus().fire(event);
    }

    public <M extends Message.Simple> NetworkDefinitionBuilder<M> defineClientMessage(@NonNull ClientProtocol protocol, @NonNull Class<M> messageType) {
        ClientMessageChannel channel = ((ClientProtocolImpl) protocol).channel(messageType);
        MessageFactory<MessageBuffer, M> factory = channel.factory();
        if (factory == null) {
            throw new NetworkRegistrationException(sourceOf(channel), "Cannot add a handler for " + messageType.getName()
                    + ", as it has no factory in client protocol '" + protocol.namespace() + "'");
        }
        return new NetworkDefinitionBuilder<>(registration -> onRegister(channel, ByteBufCodec.INSTANCE_LE, factory, registration));
    }

    /**
     * Tells an identified client that it can use the protocol.
     *
     * @param version the protocol version to use
     */
    public void startClientProtocol(int version) {
        Set<String> namespaces = new TreeSet<>();
        for (ClientCapability capability : this.session.client().capabilities()) {
            namespaces.add(capability.identifier().namespace());
        }
        namespaces.remove(GeyserClientProtocol.PROTOCOL.namespace());

        List<String> numbered = new ArrayList<>(namespaces);
        numbered.addFirst(GeyserClientProtocol.PROTOCOL.namespace());

        this.clientNamespaces = List.copyOf(numbered);

        ClientMessageHandler.registerHandlers(this.session);
        ClientHandshake.sendNamespaces(this.session, version, this.clientNamespaces);
    }

    @VisibleForTesting
    <M extends Message<MessageBuffer>> String onRegister(@NonNull NetworkChannel channel, @NonNull MessageFactory<MessageBuffer, M> messageFactory, NetworkDefinitionBuilder.@NonNull RegistrationImpl<M> registration) {
        boolean java = !(channel instanceof PacketChannelImpl packetChannel) || packetChannel.isJava();
        return this.onRegister(channel, java ? ByteBufCodec.INSTANCE : ByteBufCodec.INSTANCE_LE, messageFactory, registration);
    }

    @SuppressWarnings("unchecked")
    private <T extends MessageBuffer, M extends Message<T>> String onRegister(@NonNull NetworkChannel channel, @NonNull MessageCodec<? extends T> codec,
                                                                              @NonNull MessageFactory<T, M> messageFactory, NetworkDefinitionBuilder.@NonNull RegistrationImpl<M> registration) {
        if (!(channel instanceof BaseNetworkChannel baseChannel)) {
            throw new IllegalArgumentException("Unsupported NetworkChannel implementation: " + channel.getClass().getName() + "; expected BaseNetworkChannel");
        }

        MessageHandler<M> handler;
        int priority;

        NetworkDefinitionBuilder.HandlerEntry<M> bidirectional = registration.handler();
        NetworkDefinitionBuilder.SidedHandlerEntry<M> clientbound = registration.clientbound();
        NetworkDefinitionBuilder.SidedHandlerEntry<M> serverbound = registration.serverbound();

        if (bidirectional != null) {
            handler = bidirectional.handler();
            priority = bidirectional.priority() != null ? bidirectional.priority().value() : 0;
        } else {
            handler = null;

            int cbPriority = clientbound != null && clientbound.priority() != null ? clientbound.priority().value() : Integer.MIN_VALUE;
            int sbPriority = serverbound != null && serverbound.priority() != null ? serverbound.priority().value() : Integer.MIN_VALUE;
            priority = Math.max(cbPriority, sbPriority);

            if (priority == Integer.MIN_VALUE) {
                priority = 0;
            }
        }

        // register() guarantees at least one handler, and handlers are always the registering extension's own code
        Object owner = handler != null ? handler : clientbound != null ? clientbound.handler() : serverbound.handler();
        String source = sourceOf(owner, channel);
        String namespace = source != null ? source : "unknown";

        synchronized (this) {
            List<MessageDefinition<?, ?>> existing = this.definitions.getOrDefault(channel, List.of());

            String name;
            if (registration.tag() != null) {
                name = namespace + ":" + registration.tag();
                if (hasName(existing, name)) {
                    throw new NetworkRegistrationException(source, "A handler named '" + name + "' is already registered for channel '"
                            + channel.identifier() + "'. Tags must be unique among your handlers on a pipeline.");
                }
            } else {
                // Netty-style generated name; lambda class names are meaningless, so those are named after the message type
                Class<?> handlerClass = owner.getClass();
                String base = handlerClass.isHidden() || handlerClass.isSynthetic() || handlerClass.isAnonymousClass()
                        ? baseChannel.messageType().getSimpleName() : handlerClass.getSimpleName();
                int index = 0;
                do {
                    name = namespace + ":" + base + "#" + index++;
                } while (hasName(existing, name));
            }

            MessageDefinition<T, M> definition = new MessageDefinition<>(channel,
                    (MessageCodec<T>) codec,
                    messageFactory,
                    handler,
                    clientbound != null ? clientbound.handler() : null,
                    serverbound != null ? serverbound.handler() : null,
                    priority,
                    clientbound != null && clientbound.priority() != null ? clientbound.priority().value() : null,
                    serverbound != null && serverbound.priority() != null ? serverbound.priority().value() : null,
                    source,
                    name,
                    qualify(registration.beforeTag(), namespace),
                    qualify(registration.afterTag(), namespace)
            );

            this.registerMessage(channel, definition);
            return name;
        }
    }

    private static boolean hasName(List<MessageDefinition<?, ?>> definitions, String name) {
        for (MessageDefinition<?, ?> definition : definitions) {
            if (definition.name().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static @Nullable String qualify(@Nullable String anchor, String namespace) {
        if (anchor == null) {
            return null;
        }
        return anchor.contains(":") ? anchor : namespace + ":" + anchor;
    }

    @Override
    public @NonNull JavaState javaState() {
        return this.javaState;
    }

    @Override
    @Nonnull
    public Set<NetworkChannel> registeredChannels() {
        return Set.copyOf(this.definitions.keySet());
    }

    @Override
    public <T extends MessageBuffer> void send(@NonNull NetworkChannel channel, @NonNull Message<T> message, @NonNull MessageDirection direction, @NonNull MessageFlag... flags) {
        Set<MessageFlag> flagSet = flags.length == 0 ? Set.of() : new HashSet<>(Arrays.asList(flags));
        if (channel.isPacket() && message instanceof Message.PacketBase<T> packetBase) {
            if (packetBase instanceof BedrockPacketMessage<?> packetMessage) {
                if (direction == MessageDirection.CLIENTBOUND) {
                    if (flagSet.contains(PacketFlag.IMMEDIATE)) {
                        this.session.sendUpstreamPacketImmediately(packetMessage.packet());
                    } else {
                        this.session.sendUpstreamPacket(packetMessage.packet());
                    }
                } else {
                    this.session.getUpstream().getSession().getPacketHandler().handlePacket(packetMessage.packet());
                }
            } else if (packetBase instanceof JavaPacketMessage<?> packetMessage) {
                MinecraftPacket javaPacket = packetMessage.packet();
                if (direction == MessageDirection.CLIENTBOUND) {
                    this.session.ensureInEventLoop(() -> Registries.JAVA_PACKET_TRANSLATORS.translate(javaPacket.getClass(), javaPacket, this.session, true));
                } else {
                    this.session.sendDownstreamPacket(javaPacket);
                }
            } else if (packetBase instanceof Message.Packet packet) {
                if (!(channel instanceof RawPacketChannelImpl packetChannel)) {
                    throw new NetworkRegistrationException(sourceOf(packet, channel),
                            "Message.Packet may only be sent over a RawPacketChannel, but channel '" + channel.identifier()
                                    + "' is a " + channel.getClass().getSimpleName() + ". "
                                    + "Use PacketChannel.bedrock(...)/java(...) with a wrapped packet, or register a RawPacketChannel instead.");
                }
                int packetId = packetChannel.packetId();

                if (packetChannel.isJava()) {
                    ProtocolState state = this.javaState(direction);
                    if (packetChannel.protocolState() != state) {
                        throw new NetworkDispatchException(sourceOf(channel),
                                "Raw Java packet channel '" + channel.identifier() + "' is for the " + packetChannel.protocolState()
                                        + " protocol state, but the connection is in " + state + " for " + direction.name().toLowerCase(Locale.ROOT) + " packets.");
                    }

                    ByteBufMessageBuffer buffer = ByteBufCodec.INSTANCE.createBuffer();
                    encode(channel, packet, buffer);

                    MinecraftProtocol protocol = this.session.getDownstream().getSession().getPacketProtocol();
                    Packet javaPacket;
                    if (direction == MessageDirection.CLIENTBOUND) {
                        javaPacket = protocol.getInboundPacketRegistry().createClientboundPacket(packetId, buffer.buffer());
                    } else {
                        javaPacket = protocol.getOutboundPacketRegistry().createServerboundPacket(packetId, buffer.buffer());
                    }

                    if (javaPacket == null) {
                        throw new NetworkDispatchException(sourceOf(channel),
                                "No Java packet definition found for packet ID " + packetId + " (channel '" + channel.identifier()
                                        + "'). Check the packet ID supplied to RawPacketChannel.java(...) against the current Java protocol.");
                    }

                    if (direction == MessageDirection.CLIENTBOUND) {
                        this.session.ensureInEventLoop(() -> Registries.JAVA_PACKET_TRANSLATORS.translate(javaPacket.getClass(), javaPacket, this.session, true));
                    } else {
                        this.session.sendDownstreamPacket(javaPacket);
                    }
                } else {
                    ByteBufMessageBuffer buffer = ByteBufCodec.INSTANCE_LE.createBuffer();
                    encode(channel, packet, buffer);

                    BedrockCodec codec = this.session.getUpstream().getSession().getCodec();
                    BedrockCodecHelper helper = this.session.getUpstream().getCodecHelper();

                    BedrockPacket bedrockPacket;
                    if (direction == MessageDirection.CLIENTBOUND && codec.getPacketDefinition(packetId) != null) {
                        bedrockPacket = unknownPacket(packetId, buffer.buffer()); // Geyser doesn't read all packets that it sends
                    } else {
                        bedrockPacket = codec.tryDecode(helper, buffer.buffer(), packetId);
                    }
                    if (bedrockPacket == null) {
                        throw new NetworkDispatchException(sourceOf(channel),
                                "No Bedrock packet definition found for packet ID " + packetId + " (channel '" + channel.identifier()
                                        + "'). Check the packet ID supplied to RawPacketChannel.bedrock(...) against the active Bedrock codec.");
                    }

                    // Clientbound packets are sent upstream, serverbound packets are sent downstream
                    if (direction == MessageDirection.CLIENTBOUND) {
                        if (flagSet.contains(PacketFlag.IMMEDIATE)) {
                            this.session.sendUpstreamPacketImmediately(bedrockPacket);
                        } else {
                            this.session.sendUpstreamPacket(bedrockPacket);
                        }
                    } else {
                        this.session.getUpstream().getSession().getPacketHandler().handlePacket(bedrockPacket);
                    }
                }
            }

            return;
        }

        // TODO: Clientbound plugin messages, for Bedrock proxies in front of Geyser that have their
        //       own plugin messaging (i.e. WaterdogPE)
        if (direction != MessageDirection.SERVERBOUND) {
            throw new IllegalArgumentException("Non-packet network channels only support SERVERBOUND sending (custom payload to the Java server)");
        }

        MessageDefinition<T, Message<T>> definition = this.findMessageDefinition(channel, message);

        T buffer = definition.codec.createBuffer();
        encode(channel, message, buffer);

        Key channelKey = Key.key(channel.identifier().toString());
        byte[] data = buffer.serialize();

        ServerboundCustomPayloadPacket packet = new ServerboundCustomPayloadPacket(channelKey, data);
        this.session.sendDownstreamPacket(packet);
    }

    @Override
    public void sendPacket(@NonNull Extension sender, @NonNull Object packet, @NonNull MessageDirection direction, @NonNull MessageFlag... flags) {
        PacketChannel<?> channel = packet instanceof BedrockPacket ? PacketChannel.bedrock(sender, packet.getClass()) : PacketChannel.java(sender, packet.getClass());
        this.send(channel, Message.Packet.of(packet), direction, flags);
    }

    @Override
    public void send(@NonNull ClientProtocol protocol, Message.@NonNull Simple message) {
        BedrockPacket packet = this.createClientPacket(protocol, message);
        if (packet != null) {
            this.session.sendUpstreamPacket(packet);
        }
    }

    public @Nullable BedrockPacket createClientPacket(@NonNull ClientProtocol protocol, Message.@NonNull Simple message) {
        ClientMessageChannel channel = ((ClientProtocolImpl) protocol).channel(message.getClass());
        int namespace = this.clientNamespaces.indexOf(protocol.namespace());
        if (namespace == -1) {
            GeyserImpl.getInstance().getLogger().debug("Not sending " + message.getClass().getName() + ", as the client does not have the namespace " + protocol.namespace());
            return null;
        }

        ByteBufMessageBuffer buffer = ByteBufCodec.INSTANCE_LE.createBuffer();
        encode(channel, message, buffer);
        byte[] data = this.dispatchRaw(channel, MessageDirection.CLIENTBOUND, buffer.serialize());
        if (data == null) {
            return null;
        }

        ByteBuf payload = Unpooled.buffer();
        VarInts.writeUnsignedInt(payload, namespace);
        VarInts.writeUnsignedInt(payload, channel.id());
        payload.writeBytes(data);
        return unknownPacket(ClientProtocolDecoder.PACKET_ID, payload);
    }

    @SuppressWarnings("unchecked")
    public @Nullable BedrockPacket handleBedrockPacket(BedrockPacket packet, MessageDirection direction) {
        if (this.packetChannels.isEmpty()) {
            return packet; // Avoid processing anything if we have nothing to handle
        }

        BedrockPacketDefinition<BedrockPacket> definition = null;
        for (PacketChannelImpl channel : this.packetChannels) {
            if (channel.isJava()) {
                continue;
            }

            boolean handled;
            if (channel.messageType().isInstance(packet)) {
                AtomicReference<Message<?>> message = new AtomicReference<>(new BedrockPacketMessage<>(packet));
                handled = !this.dispatch(channel, direction, def -> message.get(), (def, changed) -> message.set(changed));
                packet = ((BedrockPacketMessage<?>) message.get()).packet();
            } else {
                if (!(channel instanceof RawPacketChannel raw)) {
                    continue;
                }
                if (definition == null) {
                    BedrockCodec codec = this.session.getUpstream().getSession().getCodec();
                    definition = codec.getPacketDefinition((Class<BedrockPacket>) packet.getClass());
                }
                if (definition == null || raw.packetId() != definition.getId()) {
                    continue;
                }

                byte[] data = this.serialize(packet);
                byte[] result = this.dispatchRaw(channel, direction, data);
                handled = result == null;
                if (!handled && result != data) {
                    if (direction == MessageDirection.CLIENTBOUND) {
                        // Geyser doesn't read all packets that it sends, so this one can't be read back
                        packet = unknownPacket(raw.packetId(), Unpooled.wrappedBuffer(result));
                    } else {
                        BedrockPacketMessage<?> modified = new BedrockPacketMessage<>(definition.getFactory().get());
                        modified.postProcess(this.session, ByteBufCodec.INSTANCE_LE.createBuffer(result));
                        packet = modified.packet();
                    }
                }
            }

            if (handled) {
                return null;
            }
        }

        return packet;
    }

    public @Nullable MinecraftPacket handleJavaPacket(MinecraftPacket packet, MessageDirection direction) {
        if (this.packetChannels.isEmpty()) {
            return packet; // Avoid processing anything if we have nothing to handle
        }

        Integer packetId = null;
        for (PacketChannelImpl channel : this.packetChannels) {
            if (!channel.isJava()) {
                continue;
            }

            boolean handled;
            if (channel.messageType().isInstance(packet)) {
                AtomicReference<Message<?>> message = new AtomicReference<>(new JavaPacketMessage<>(packet));
                handled = !this.dispatch(channel, direction, def -> message.get(), (def, changed) -> message.set(changed));
                packet = ((JavaPacketMessage<?>) message.get()).packet();
            } else {
                if (!(channel instanceof RawPacketChannelImpl raw) || raw.protocolState() != this.javaState(direction)) {
                    continue;
                }
                if (packetId == null) {
                    MinecraftProtocol protocol = this.session.getDownstream().getSession().getPacketProtocol();
                    if (direction == MessageDirection.CLIENTBOUND) {
                        packetId = protocol.getInboundPacketRegistry().getClientboundId(packet.getClass());
                    } else {
                        packetId = protocol.getOutboundPacketRegistry().getServerboundId(packet.getClass());
                    }
                }
                if (raw.packetId() != packetId) {
                    continue;
                }

                ByteBuf buffer = Unpooled.buffer();
                byte[] data;
                try {
                    packet.serialize(buffer);
                    data = new byte[buffer.readableBytes()];
                    buffer.getBytes(buffer.readerIndex(), data);
                } finally {
                    buffer.release();
                }
                byte[] result = this.dispatchRaw(channel, direction, data);
                handled = result == null;
                if (!handled && result != data) {
                    ByteBuf modified = Unpooled.wrappedBuffer(result);
                    MinecraftProtocol protocol = this.session.getDownstream().getSession().getPacketProtocol();
                    packet = (MinecraftPacket) (direction == MessageDirection.CLIENTBOUND
                            ? protocol.getInboundPacketRegistry().createClientboundPacket(packetId, modified)
                            : protocol.getOutboundPacketRegistry().createServerboundPacket(packetId, modified));
                }
            }

            if (handled) {
                return null;
            }
        }

        return packet;
    }

    /**
     * Handles a message from a custom client, with the buffer at its namespace.
     *
     * @param buffer the buffer
     */
    public void handleClientMessage(@NonNull ByteBuf buffer) {
        if (buffer.readableBytes() > MAX_CLIENT_MESSAGE_SIZE) {
            throw new IllegalPacketException("Client sent a message of " + buffer.readableBytes() + " bytes, but only " + MAX_CLIENT_MESSAGE_SIZE + " are allowed");
        }

        int namespace = VarInts.readUnsignedInt(buffer);
        int id = VarInts.readUnsignedInt(buffer);
        if (namespace < 0 || namespace >= this.clientNamespaces.size()) {
            return;
        }

        ClientMessageChannel channel = this.clientChannels.get(new ClientMessageKey(this.clientNamespaces.get(namespace), id));
        if (channel == null) {
            return;
        }

        byte[] data = ByteBufUtil.getBytes(buffer);
        this.validateClientMessage(channel, data);
        this.session.ensureInEventLoop(() -> this.dispatchRaw(channel, MessageDirection.SERVERBOUND, data));
    }

    public void handleCustomPayload(@NonNull String identifier, byte @NonNull [] data) {
        for (NetworkChannel channel : this.definitions.keySet()) {
            if (!channel.isPacket() && channel.identifier().toString().equals(identifier)) {
                this.dispatch(channel, MessageDirection.CLIENTBOUND, def -> this.decode(def, data, MessageDirection.CLIENTBOUND));
                return;
            }
        }

        GeyserImpl.getInstance().getLogger().debug("Received a custom payload for an unregistered channel: " + identifier);
    }

    @VisibleForTesting
    <T extends MessageBuffer> boolean handleMessages(@NonNull NetworkChannel channel, @NonNull List<Message<T>> messages, @NonNull MessageDirection direction) {
        for (Message<T> message : messages) {
            if (!this.dispatch(channel, direction, def -> message)) {
                return false;
            }
        }
        return true;
    }

    private void validateClientMessage(ClientMessageChannel channel, byte[] data) {
        for (MessageDefinition<?, ?> definition : this.ordered(channel, MessageDirection.SERVERBOUND)) {
            if (!definition.handles(MessageDirection.SERVERBOUND)) {
                continue;
            }

            try {
                this.decode(definition, data, MessageDirection.SERVERBOUND);
            } catch (NetworkApiException e) {
                // Errors in the event loop don't disconnect the player, so malformed messages have to be found before
                throw new IllegalPacketException("Client sent a malformed " + definition.messageType().getSimpleName() + ": " + e.getCause());
            }
        }
    }

    /**
     * @return null if a handler handled the packet, a new array if one modified it, otherwise the same data
     */
    @SuppressWarnings("unchecked")
    private byte @Nullable [] dispatchRaw(@NonNull NetworkChannel channel, @NonNull MessageDirection direction, byte @NonNull [] data) {
        AtomicReference<byte[]> current = new AtomicReference<>(data);
        return this.dispatch(channel, direction, def -> this.decode(def, current.get(), direction), (def, changed) -> {
            if (changed instanceof BedrockPacketMessage<?> packetMessage) {
                current.set(this.serialize(packetMessage.packet()));
            } else {
                MessageBuffer buffer = def.codec().createBuffer();
                encode(channel, (Message<MessageBuffer>) changed, buffer);
                current.set(buffer.serialize());
            }
        }) ? current.get() : null;
    }

    private boolean dispatch(@NonNull NetworkChannel channel, @NonNull MessageDirection direction, @NonNull Function<MessageDefinition<?, ?>, Message<?>> decoder) {
        return this.dispatch(channel, direction, decoder, null);
    }

    @SuppressWarnings("unchecked")
    private boolean dispatch(@NonNull NetworkChannel channel, @NonNull MessageDirection direction, @NonNull Function<MessageDefinition<?, ?>, Message<?>> decoder,
                             @Nullable BiConsumer<MessageDefinition<MessageBuffer, ?>, Message<?>> onChanged) {
        // Each message type is decoded once and shared, so handlers of one type see each other's changes
        Map<Class<?>, Message<?>> decoded = new HashMap<>();
        for (MessageDefinition<?, ?> def : this.ordered(channel, direction)) {
            if (!def.handles(direction)) {
                continue;
            }

            Message<?> decodedMessage = decoded.computeIfAbsent(def.messageType(), type -> decoder.apply(def));
            if (decodedMessage == null) {
                continue;
            }

            MessageDefinition<MessageBuffer, Message<MessageBuffer>> definition = (MessageDefinition<MessageBuffer, Message<MessageBuffer>>) def;
            Message<MessageBuffer> message = (Message<MessageBuffer>) decodedMessage;

            MessageHandler.State state;
            try {
                if (definition.handler() != null) {
                    state = definition.handler().handle(message, direction);
                } else if (direction == MessageDirection.CLIENTBOUND) {
                    state = definition.clientboundHandler().handle(message);
                } else {
                    state = definition.serverboundHandler().handle(message);
                }
            } catch (NetworkApiException rethrow) {
                throw rethrow;
            } catch (Throwable t) {
                throw new NetworkDispatchException(definition.source(),
                        "Handler '" + definition.name() + "' for channel '" + definition.channel().identifier() + "' threw a "
                                + t.getClass().getSimpleName() + " while dispatching a "
                                + direction.name().toLowerCase(Locale.ROOT) + " "
                                + message.getClass().getName() + ". This is a bug in the handler.",
                        t);
            }

            if (state == MessageHandler.State.HANDLED) {
                return false;
            }

            if (onChanged != null && (state == MessageHandler.State.MODIFIED || state.replacement() != null)) {
                onChanged.accept(definition, state.replacement() != null ? state.replacement() : message);
                decoded.clear(); // The next handlers get the changed message
            }
        }

        return true;
    }

    @SuppressWarnings("unchecked")
    private Message<?> decode(@NonNull MessageDefinition<?, ?> def, byte @NonNull [] data, @NonNull MessageDirection direction) {
        MessageDefinition<MessageBuffer, Message<MessageBuffer>> definition = (MessageDefinition<MessageBuffer, Message<MessageBuffer>>) def;
        MessageBuffer buffer = definition.createBuffer(data);
        try {
            Message<?> message = definition.createMessage(buffer);
            if (message instanceof BedrockPacketMessage<?> packetMessage) {
                packetMessage.postProcess(this.session, (ByteBufMessageBuffer) buffer);
            }
            return message;
        } catch (NetworkApiException rethrow) {
            throw rethrow;
        } catch (Throwable t) {
            throw new NetworkDispatchException(definition.source(),
                    "Decoding a " + direction.name().toLowerCase(Locale.ROOT) + " message on channel '" + definition.channel().identifier()
                            + "' for handler '" + definition.name() + "' threw a " + t.getClass().getSimpleName() + ". This is a bug in the message factory.", t);
        }
    }

    private static UnknownPacket unknownPacket(int packetId, @NonNull ByteBuf payload) {
        UnknownPacket packet = new UnknownPacket();
        packet.setPacketId(packetId);
        packet.setPayload(payload);
        return packet;
    }

    private byte @NonNull [] serialize(@NonNull BedrockPacket packet) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            this.session.getUpstream().getSession().getCodec().tryEncode(this.session.getUpstream().getCodecHelper(), buffer, packet);
            return ByteBufUtil.getBytes(buffer);
        } finally {
            buffer.release();
        }
    }

    private List<MessageDefinition<?, ?>> ordered(@NonNull NetworkChannel channel, @NonNull MessageDirection direction) {
        PipelineKey key = new PipelineKey(channel, direction);
        List<MessageDefinition<?, ?>> ordered = this.orderCache.get(key);
        if (ordered != null) {
            return ordered;
        }

        // Ordered lazily, so anchors resolve once every extension has registered, whatever order their listeners ran in
        synchronized (this) {
            return this.orderCache.computeIfAbsent(key, k -> this.order(channel, this.definitions.getOrDefault(channel, List.of()), direction));
        }
    }

    private List<MessageDefinition<?, ?>> order(@NonNull NetworkChannel channel, @NonNull List<MessageDefinition<?, ?>> definitions, @NonNull MessageDirection direction) {
        List<MessageDefinition<?, ?>> ordered = new ArrayList<>();
        List<MessageDefinition<?, ?>> pending = new ArrayList<>();
        for (MessageDefinition<?, ?> definition : definitions) {
            (definition.anchor() == null ? ordered : pending).add(definition);
        }
        ordered.sort(Comparator.comparingInt((MessageDefinition<?, ?> definition) -> definition.priority(direction)).reversed());

        // Anchors can point at other anchored handlers, so place until nothing more resolves
        boolean progress = true;
        while (progress && !pending.isEmpty()) {
            progress = false;
            for (Iterator<MessageDefinition<?, ?>> iterator = pending.iterator(); iterator.hasNext(); ) {
                MessageDefinition<?, ?> definition = iterator.next();
                int index = anchorIndex(definition, ordered, pending);
                if (index >= 0) {
                    ordered.add(index, definition);
                    iterator.remove();
                    progress = true;
                }
            }
        }

        // Missing anchors (e.g. the other extension isn't installed) and anchor loops fall back to priority
        for (MessageDefinition<?, ?> definition : pending) {
            if (this.reportedAnchors.add(channel.identifier() + " " + definition.name())) {
                String namespace = definition.name().substring(0, definition.name().indexOf(':'));
                String message = "Handler '" + definition.name() + "' on channel '" + definition.channel().identifier() + "' is placed "
                        + (definition.beforeTag() != null ? "before" : "after") + " '" + definition.anchor()
                        + "', but no matching handler is registered, or the anchors form a loop. Placing it by priority instead.";
                if (definition.anchor().startsWith(namespace + ":")) {
                    GeyserImpl.getInstance().getLogger().warning(message + " (source: '" + namespace + "')");
                } else {
                    GeyserImpl.getInstance().getLogger().debug(message);
                }
            }

            int index = ordered.size();
            for (int i = 0; i < ordered.size(); i++) {
                if (definition.priority(direction) > ordered.get(i).priority(direction)) {
                    index = i;
                    break;
                }
            }
            ordered.add(index, definition);
        }

        return List.copyOf(ordered);
    }

    private static int anchorIndex(MessageDefinition<?, ?> definition, List<MessageDefinition<?, ?>> ordered, List<MessageDefinition<?, ?>> pending) {
        // Wait until all handlers it is anchored to are placed, so "after x:*" really is after all of them
        for (MessageDefinition<?, ?> other : pending) {
            if (other != definition && (matches(definition.beforeTag(), other) || matches(definition.afterTag(), other))) {
                return -1;
            }
        }

        int index = -1;
        for (int i = 0; i < ordered.size(); i++) {
            if (matches(definition.beforeTag(), ordered.get(i))) {
                return i;
            }
            if (matches(definition.afterTag(), ordered.get(i))) {
                index = i + 1;
            }
        }
        return index;
    }

    private static boolean matches(@Nullable String anchor, MessageDefinition<?, ?> other) {
        if (anchor == null) {
            return false;
        }
        return anchor.endsWith(":*") ? other.name().startsWith(anchor.substring(0, anchor.length() - 1)) : other.name().equals(anchor);
    }

    @SuppressWarnings("unchecked")
    @NonNull
    private <T extends MessageBuffer, M extends Message<T>> MessageDefinition<T, M> findMessageDefinition(@NonNull NetworkChannel channel, @NonNull Message<T> message) {
        List<MessageDefinition<?, ?>> definitions = this.definitions.get(channel);
        if (definitions == null || definitions.isEmpty()) {
            throw new IllegalArgumentException("No message definition registered for channel: " + channel);
        }

        for (MessageDefinition<?, ?> definition : definitions) {
            if (definition.messageType().isInstance(message)) {
                return (MessageDefinition<T, M>) definition;
            }
        }

        throw new IllegalArgumentException("No suitable message definition found for channel: " + channel + " and message type: " + message.getClass());
    }

    private synchronized void registerMessage(@NonNull NetworkChannel channel, @NonNull MessageDefinition<?, ?> definition) {
        this.definitions.computeIfAbsent(channel, key -> new CopyOnWriteArrayList<>()).add(definition);
        this.orderCache.keySet().removeIf(key -> key.channel().equals(channel));

        if (channel.isPacket() && channel instanceof PacketChannelImpl packetChannel && !this.packetChannels.contains(packetChannel)) {
            this.packetChannels.add(packetChannel);
            // Raw channels come last, as typed channels can't see what they modified
            this.packetChannels.sort(Comparator.comparing(RawPacketChannel.class::isInstance));
        }

        if (channel instanceof ClientMessageChannel messageChannel) {
            this.clientChannels.putIfAbsent(new ClientMessageKey(messageChannel.namespace(), messageChannel.id()), messageChannel);
        }
    }

    private ProtocolState javaState(MessageDirection direction) {
        return direction == MessageDirection.CLIENTBOUND ? this.javaState.inbound() : this.javaState.outbound();
    }

    private static <T extends MessageBuffer> void encode(@NonNull NetworkChannel channel, @NonNull Message<T> message, @NonNull T buffer) {
        try {
            message.encode(buffer);
        } catch (NetworkApiException rethrow) {
            throw rethrow;
        } catch (Throwable t) {
            throw new NetworkDispatchException(sourceOf(message, channel),
                    "Encoding " + message.getClass().getName() + " threw a " + t.getClass().getSimpleName()
                            + " on channel '" + channel.identifier()
                            + "'. This is a bug in the message implementation.", t);
        }
    }

    private static @Nullable String sourceOf(@NonNull Object owner, @NonNull NetworkChannel channel) {
        if (owner.getClass().getClassLoader() instanceof GeyserExtensionClassLoader loader) {
            return loader.description().id();
        }

        return sourceOf(channel);
    }

    private static @Nullable String sourceOf(NetworkChannel channel) {
        if (channel == null) {
            return null;
        }

        String ns = channel.identifier().namespace();
        return ns.isBlank() ? null : ns;
    }

    private record PipelineKey(NetworkChannel channel, MessageDirection direction) {
    }

    private record ClientMessageKey(String namespace, int id) {
    }

    public record MessageDefinition<T extends MessageBuffer, M extends Message<T>>(
            @NonNull NetworkChannel channel,
            @NonNull MessageCodec<T> codec,
            @NonNull MessageFactory<T, M> messageFactory,
            @Nullable MessageHandler<M> handler,
            MessageHandler.Sided<M> clientboundHandler,
            MessageHandler.Sided<M> serverboundHandler,
            int priority,
            @Nullable Integer clientboundPriority,
            @Nullable Integer serverboundPriority,
            @Nullable String source,
            @NonNull String name,
            @Nullable String beforeTag,
            @Nullable String afterTag
    ) {

        @NonNull
        public T createBuffer(byte @NonNull[] data) {
            return this.codec.createBuffer(data);
        }

        @NonNull
        public M createMessage(@NonNull T buffer) {
            return this.messageFactory.create(buffer);
        }

        public @NonNull Class<?> messageType() {
            return ((BaseNetworkChannel) this.channel).messageType();
        }

        public boolean handles(@NonNull MessageDirection direction) {
            return this.handler != null || (direction == MessageDirection.CLIENTBOUND ? this.clientboundHandler != null : this.serverboundHandler != null);
        }

        public @Nullable String anchor() {
            return this.beforeTag != null ? this.beforeTag : this.afterTag;
        }

        public int priority(@NonNull MessageDirection direction) {
            if (this.handler != null) {
                return this.priority;
            }

            if (direction == MessageDirection.CLIENTBOUND) {
                return this.clientboundPriority != null ? this.clientboundPriority : 0;
            }

            return this.serverboundPriority != null ? this.serverboundPriority : 0;
        }
    }
}
