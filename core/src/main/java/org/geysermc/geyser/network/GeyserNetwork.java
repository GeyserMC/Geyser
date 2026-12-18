/*
 * Copyright (c) 2025 GeyserMC. http://geysermc.org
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
import io.netty.buffer.Unpooled;
import net.kyori.adventure.key.Key;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.BedrockPacketDefinition;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.extension.GeyserExtensionClassLoader;
import org.geysermc.geyser.api.event.bedrock.SessionDefineNetworkChannelsEvent;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

public class GeyserNetwork implements Network {
    private final GeyserSession session;
    private final GeyserJavaState javaState;

    // Registered from several threads (transport, auth, tick loop) and read on every packet
    private final Map<NetworkChannel, List<MessageDefinition<?, ?>>> definitions = new ConcurrentHashMap<>();
    private final List<PacketChannel> packetChannels = new CopyOnWriteArrayList<>();

    public GeyserNetwork(GeyserSession session) {
        this.session = session;
        this.javaState = new GeyserJavaState(session);
    }

    public void defineNetworkChannels(SessionDefineNetworkChannelsEvent.@NonNull State state) {
        SessionDefineNetworkChannelsEvent event = new SessionDefineNetworkChannelsEvent(session, state) {

            @Override
            public <M extends Message<MessageBuffer>> Builder.@NonNull Initial<M> define(@NonNull NetworkChannel channel, @NonNull MessageFactory<MessageBuffer, M> messageFactory) {
                return new NetworkDefinitionBuilder<>(registration -> onRegister(channel, ByteBufCodec.INSTANCE, messageFactory, registration));
            }

            @Override
            public <T extends MessageBuffer, M extends Message<T>> Builder.@NonNull Initial<M> define(@NonNull NetworkChannel channel, @NonNull MessageCodec<T> codec, @NonNull MessageFactory<T, M> messageFactory) {
                return new NetworkDefinitionBuilder<>(registration -> onRegister(channel, codec, messageFactory, registration));
            }
        };

        GeyserImpl.getInstance().getEventBus().fire(event);
    }

    @VisibleForTesting
    <M extends Message<MessageBuffer>> void onRegister(@NonNull NetworkChannel channel, @NonNull MessageFactory<MessageBuffer, M> messageFactory, NetworkDefinitionBuilder.@NonNull RegistrationImpl<M> registration) {
        this.onRegister(channel, ByteBufCodec.INSTANCE, messageFactory, registration);
    }

    @SuppressWarnings("unchecked")
    private <T extends MessageBuffer, M extends Message<T>> void onRegister(@NonNull NetworkChannel channel, @NonNull MessageCodec<? extends T> codec,
                                                                            @NonNull MessageFactory<T, M> messageFactory, NetworkDefinitionBuilder.@NonNull RegistrationImpl<M> registration) {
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

        MessageDefinition<T, M> definition = new MessageDefinition<>((MessageCodec<T>) codec,
                messageFactory,
                handler,
                clientbound != null ? clientbound.handler() : null,
                serverbound != null ? serverbound.handler() : null,
                priority,
                clientbound != null && clientbound.priority() != null ? clientbound.priority().value() : null,
                serverbound != null && serverbound.priority() != null ? serverbound.priority().value() : null,
                sourceOf(owner, channel),
                registration.tag(),
                registration.beforeTag(),
                registration.afterTag()
        );

        this.registerMessage(channel, definition);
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
                    Registries.JAVA_PACKET_TRANSLATORS.translate(javaPacket.getClass(), javaPacket, this.session, true);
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
                        Registries.JAVA_PACKET_TRANSLATORS.translate(javaPacket.getClass(), javaPacket, this.session, true);
                    } else {
                        this.session.sendDownstreamPacket(javaPacket);
                    }
                } else {
                    ByteBufMessageBuffer buffer = ByteBufCodec.INSTANCE_LE.createBuffer();
                    encode(channel, packet, buffer);

                    BedrockCodec codec = this.session.getUpstream().getSession().getCodec();
                    BedrockCodecHelper helper = this.session.getUpstream().getCodecHelper();

                    BedrockPacket bedrockPacket = codec.tryDecode(helper, buffer.buffer(), packetId);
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

        // TODO: Proxy level-support for sending custom payloads up to the proxy if Geyser is on
        //       the backend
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

    @Nullable
    public <T extends MessageBuffer> Message<T> createMessage(@NonNull NetworkChannel channel, byte @NonNull[] data, @NotNull MessageDirection direction) {
        return this.createMessage0(channel, definition -> definition.createBuffer(data), direction);
    }

    @Nullable
    public <T extends MessageBuffer> Message<T> createMessage(@NonNull NetworkChannel channel, @NonNull T buffer, @NotNull MessageDirection direction) {
        return this.createMessage0(channel, def -> buffer, direction);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private <T extends MessageBuffer, M extends Message<T>> M createMessage0(@NonNull NetworkChannel channel, @NonNull Function<MessageDefinition<T, M>, T> creator, @NotNull MessageDirection direction) {
        List<MessageDefinition<?, ?>> definitions = this.definitions.get(channel);
        if (definitions == null || definitions.isEmpty()) {
            throw new IllegalArgumentException("No message definition registered for channel: " + channel);
        }

        for (MessageDefinition<?, ?> def : definitions) {
            if (def.handler == null) {
                if (direction == MessageDirection.CLIENTBOUND && def.clientboundHandler == null) {
                    continue;
                }
                if (direction == MessageDirection.SERVERBOUND && def.serverboundHandler == null) {
                    continue;
                }
            }

            MessageDefinition<T, M> definition = (MessageDefinition<T, M>) def;
            T buffer = creator.apply(definition);
            try {
                M message = definition.createMessage(buffer);
                if (message instanceof BedrockPacketMessage<?> packetMessage) {
                    packetMessage.postProcess(this.session, (ByteBufMessageBuffer) buffer);
                }

                return message;
            } catch (NetworkApiException rethrow) {
                throw rethrow;
            } catch (Throwable t) {
                throw new NetworkDispatchException(definition.source(),
                        "Decoding a " + direction.name().toLowerCase(Locale.ROOT) + " message on channel '" + channel.identifier()
                                + "' threw a " + t.getClass().getSimpleName() + ". This is a bug in the message factory.", t);
            }
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    public boolean handleBedrockPacket(BedrockPacket packet, MessageDirection direction) {
        if (this.packetChannels.isEmpty()) {
            return true; // Avoid processing anything if we have nothing to handle
        }

        BedrockPacketDefinition<BedrockPacket> definition = null;
        for (PacketChannel channel : this.packetChannels) {
            PacketChannelImpl impl = (PacketChannelImpl) channel;
            if (impl.isJava()) {
                continue;
            }

            boolean typedMatch = impl.messageType().isInstance(packet);
            if (!typedMatch) {
                if (!(channel instanceof RawPacketChannel raw)) {
                    continue;
                }
                if (definition == null) {
                    BedrockCodec codec = this.session.getUpstream().getSession().getCodec();
                    definition = codec.getPacketDefinition((Class<BedrockPacket>) packet.getClass());
                }
                if (raw.packetId() != definition.getId()) {
                    continue;
                }
            }

            List<Message<ByteBufMessageBuffer>> messages = new ArrayList<>();
            if (typedMatch) {
                messages.add(new BedrockPacketMessage<>(packet));
            } else {
                ByteBuf buffer = Unpooled.buffer();
                try {
                    definition.getSerializer().serialize(buffer, this.session.getUpstream().getCodecHelper(), packet);

                    byte[] data = new byte[buffer.readableBytes()];
                    buffer.getBytes(buffer.readerIndex(), data);

                    Message<ByteBufMessageBuffer> message = this.createMessage(channel, data, direction);
                    if (message != null) {
                        messages.add(message);
                    }
                } finally {
                    buffer.release();
                }
            }

            boolean handled = this.handleMessages(channel, messages, direction);
            if (!handled) {
                return false;
            }
        }

        return true;
    }

    public boolean handleJavaPacket(MinecraftPacket packet, MessageDirection direction) {
        if (this.packetChannels.isEmpty()) {
            return true; // Avoid processing anything if we have nothing to handle
        }

        Integer packetId = null;
        for (PacketChannel channel : this.packetChannels) {
            PacketChannelImpl impl = (PacketChannelImpl) channel;
            if (!impl.isJava()) {
                continue;
            }

            boolean typedMatch = impl.messageType().isInstance(packet);
            if (!typedMatch) {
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
            }

            List<Message<ByteBufMessageBuffer>> messages = new ArrayList<>();
            if (typedMatch) {
                messages.add(new JavaPacketMessage<>(packet));
            } else {
                ByteBuf buffer = Unpooled.buffer();
                try {
                    packet.serialize(buffer);

                    byte[] data = new byte[buffer.readableBytes()];
                    buffer.getBytes(buffer.readerIndex(), data);

                    Message<ByteBufMessageBuffer> message = this.createMessage(channel, data, direction);
                    if (message != null) {
                        messages.add(message);
                    }
                } finally {
                    buffer.release();
                }
            }

            boolean handled = this.handleMessages(channel, messages, direction);
            if (!handled) {
                return false;
            }
        }

        return true;
    }

    @SuppressWarnings("unchecked")
    public <T extends MessageBuffer> boolean handleMessages(@NonNull NetworkChannel channel, @NonNull List<Message<T>> messages, @NonNull MessageDirection direction) {
        List<MessageDefinition<?, ?>> rawList = this.definitions.get(channel);
        if (rawList == null || rawList.isEmpty()) {
            return true;
        }

        // Build a direction-aware ordered list while preserving pipeline tag anchors
        List<MessageDefinition<?, ?>> ordered = new ArrayList<>();
        List<MessageDefinition<?, ?>> unpinnedBlock = new ArrayList<>();
        for (MessageDefinition<?, ?> def : rawList) {
            boolean pinned = def.tag() != null || def.beforeTag() != null || def.afterTag() != null;
            if (pinned) {
                // flush any accumulated unpinned block sorted by effective priority for this direction
                if (!unpinnedBlock.isEmpty()) {
                    unpinnedBlock.sort((a, b) -> Integer.compare(
                            b.priority(direction),
                            a.priority(direction)
                    ));
                    ordered.addAll(unpinnedBlock);
                    unpinnedBlock.clear();
                }
                ordered.add(def);
            } else {
                unpinnedBlock.add(def);
            }
        }
        if (!unpinnedBlock.isEmpty()) {
            unpinnedBlock.sort((a, b) -> Integer.compare(
                    b.priority(direction),
                    a.priority(direction)
            ));
            ordered.addAll(unpinnedBlock);
            unpinnedBlock.clear();
        }

        for (Message<T> message : messages) {
            for (MessageDefinition<?, ?> def : ordered) {
                if (!(channel instanceof BaseNetworkChannel base)) {
                    throw new IllegalArgumentException("Unsupported NetworkChannel implementation: " + channel.getClass().getName() + "; expected BaseNetworkChannel");
                }

                if (message instanceof Message.PacketWrapped<?, ?> wrapped && !base.messageType().isInstance(wrapped.packet())) {
                    continue;
                } else if (!(message instanceof Message.PacketWrapped<?, ?>) && !base.messageType().isInstance(message)) {
                    continue;
                }

                MessageDefinition<T, Message<T>> definition = (MessageDefinition<T, Message<T>>) def;

                MessageHandler.State state;
                try {
                    if (definition.handler != null) {
                        state = definition.handler.handle(message, direction);
                    } else if (direction == MessageDirection.CLIENTBOUND && definition.clientboundHandler != null) {
                        state = definition.clientboundHandler.handle(message);
                    } else if (direction == MessageDirection.SERVERBOUND && definition.serverboundHandler != null) {
                        state = definition.serverboundHandler.handle(message);
                    } else {
                        continue; // no suitable handler; try next definition
                    }
                } catch (NetworkApiException rethrow) {
                    // Already a Network API exception with proper blame attribution; let it propagate.
                    throw rethrow;
                } catch (Throwable t) {
                    String handlerName = definition.tag() != null ? "Handler '" + definition.tag() + "'" : "Handler";
                    throw new NetworkDispatchException(definition.source(),
                            handlerName + " for channel '" + channel.identifier() + "' threw a "
                                    + t.getClass().getSimpleName() + " while dispatching a "
                                    + direction.name().toLowerCase(Locale.ROOT) + " "
                                    + message.getClass().getName() + ". This is a bug in the handler.",
                            t);
                }

                if (state == MessageHandler.State.HANDLED) {
                    return false;
                }
            }
        }

        return true;
    }

    @SuppressWarnings("unchecked")
    @NonNull
    private <T extends MessageBuffer, M extends Message<T>> MessageDefinition<T, M> findMessageDefinition(@NonNull NetworkChannel channel, @NonNull Message<T> message) {
        List<MessageDefinition<?, ?>> definitions = this.definitions.get(channel);
        if (definitions == null || definitions.isEmpty()) {
            throw new IllegalArgumentException("No message definition registered for channel: " + channel);
        }

        MessageDefinition<T, Message<T>> definition = null;
        for (MessageDefinition<?, ?> def : definitions) {
            if (channel instanceof BaseNetworkChannel baseChannel) {
                if (baseChannel.messageType().isInstance(message)) {
                    definition = (MessageDefinition<T, Message<T>>) def;
                    break;
                }
            }
        }

        if (definition == null) {
            throw new IllegalArgumentException("No suitable message definition found for channel: " + channel + " and message type: " + message.getClass());
        }

        return (MessageDefinition<T, M>) definition;
    }

    private synchronized <T extends MessageBuffer, M extends Message<T>> void registerMessage(@NonNull NetworkChannel channel, @NonNull MessageDefinition<T, M> definition) {
        List<MessageDefinition<?, ?>> list = this.definitions.getOrDefault(channel, List.of());

        // Determine the insert position based on pipeline tags or priority
        int insertIndex = -1;
        if (definition.beforeTag() != null) {
            for (int i = 0; i < list.size(); i++) {
                MessageDefinition<?, ?> existing = list.get(i);
                if (definition.beforeTag().equals(existing.tag())) {
                    insertIndex = i;
                    break;
                }
            }
        } else if (definition.afterTag() != null) {
            for (int i = 0; i < list.size(); i++) {
                MessageDefinition<?, ?> existing = list.get(i);
                if (definition.afterTag().equals(existing.tag())) {
                    insertIndex = i + 1;
                    break;
                }
            }
        }

        if (insertIndex == -1) {
            if (definition.beforeTag() != null || definition.afterTag() != null) {
                String relation = definition.beforeTag() != null ? "before" : "after";
                String anchor = definition.beforeTag() != null ? definition.beforeTag() : definition.afterTag();
                throw new NetworkRegistrationException(definition.source(),
                        "Pipeline anchor tag '" + anchor + "' referenced by " + relation + "(...) was not found for channel '"
                                + channel.identifier() + "'. Make sure the handler that calls .tag(\"" + anchor
                                + "\") is registered before this one, or remove the " + relation + "(...) call.");
            }

            // Fallback: insert by descending priority
            insertIndex = list.size();
            for (int i = 0; i < list.size(); i++) {
                MessageDefinition<?, ?> existing = list.get(i);
                if (definition.priority() > existing.priority()) {
                    insertIndex = i;
                    break;
                }
            }
        }

        this.definitions.computeIfAbsent(channel, key -> new CopyOnWriteArrayList<>()).add(insertIndex, definition);

        if (channel.isPacket() && channel instanceof PacketChannel packetChannel && !this.packetChannels.contains(packetChannel)) {
            this.packetChannels.add(packetChannel);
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

    public record MessageDefinition<T extends MessageBuffer, M extends Message<T>>(
            @NonNull MessageCodec<T> codec,
            @NonNull MessageFactory<T, M> messageFactory,
            @Nullable MessageHandler<M> handler,
            MessageHandler.Sided<M> clientboundHandler,
            MessageHandler.Sided<M> serverboundHandler,
            int priority,
            @Nullable Integer clientboundPriority,
            @Nullable Integer serverboundPriority,
            @Nullable String source,
            @Nullable String tag,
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
