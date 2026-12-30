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

package org.geysermc.geyser.api.event.bedrock;

import org.checkerframework.common.returnsreceiver.qual.This;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.connection.ConnectionEvent;
import org.geysermc.geyser.api.network.ClientProtocol;
import org.geysermc.geyser.api.network.NetworkChannel;
import org.geysermc.geyser.api.network.PacketChannel;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageCodec;
import org.geysermc.geyser.api.network.message.MessageFactory;
import org.geysermc.geyser.api.network.message.MessageHandler;
import org.geysermc.geyser.api.network.message.MessagePriority;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Consumer;

/**
 * Called whenever Geyser is registering network channels.
 * <p>
 * It is important to note that this event may be called multiple times during a
 * session's lifecycle, as channels can be registered at different stages of the connection.
 * It is always important to check the {@link State} of the connection through {@link #state()}
 * before registering channels to avoid creating multiple listeners that are only intended
 * to be registered once.
 * <p>
 * It is typically advised to register channels at the {@link State#LOGGED_IN} state unless
 * creating a developer tool, such as a packet logger, that will never be used in production.
 * This is the latest point at which channels can be registered, and is when clients will be
 * fully established. Registering earlier means certain client information is unavailable or
 * potentially unverified (i.e., Bedrock usernames), and exposes your handlers to clients that
 * have not yet been validated, increasing the impact of an L7 attack.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public abstract class SessionDefineNetworkChannelsEvent extends ConnectionEvent {
    private final State state;

    public SessionDefineNetworkChannelsEvent(GeyserConnection connection, State state) {
        super(connection);

        this.state = state;
    }

    /**
     * Gets the state of the connection at the time of channel registration.
     *
     * @return the registration state
     */
    public State state() {
        return this.state;
    }

    /**
     * Defines the registration of a new network channel with a message factory.
     *
     * @param channel the channel to register
     * @param messageFactory the factory used to create messages from the buffer
     * @param <M> the message type created by the factory
     * @return a registration builder to configure handlers
     */
    public abstract <M extends Message<MessageBuffer>> Builder.Initial<M> define(NetworkChannel channel, MessageFactory<MessageBuffer, M> messageFactory);

    /**
     * Defines the registration of a packet channel, whose handlers receive the packet itself.
     *
     * @param channel the packet channel to register
     * @param <P> the packet class
     * @return a registration builder to configure handlers
     */
    public abstract <P> Builder.Initial<Message.PacketWrapped<MessageBuffer, P>> define(PacketChannel<P> channel);

    /**
     * Defines the registration of a new network channel with a codec and message factory.
     *
     * @param channel the channel to register
     * @param codec the codec to use to encode/decode the buffer
     * @param messageFactory the factory used to create messages from the buffer
     * @param <T> the buffer type
     * @param <M> the message type created by the factory
     * @return a registration builder to configure handlers
     */
    public abstract <T extends MessageBuffer, M extends Message<T>> Builder.Initial<M> define(NetworkChannel channel, MessageCodec<T> codec, MessageFactory<T, M> messageFactory);

    /**
     * Defines the registration of a message that is exchanged with custom Bedrock clients.
     *
     * @param protocol the protocol that the message belongs to
     * @param messageType the class of the message, which must have a factory in the protocol
     * @param <M> the message type
     * @return a registration builder to configure handlers
     */
    public abstract <M extends Message.Simple> Builder.Initial<M> define(ClientProtocol protocol, Class<M> messageType);

    /**
     * Registration builder for attaching handlers to a channel.
     *
     * @param <M> the message type
     */
    public interface Builder<M extends Message<? extends MessageBuffer>> {

        /**
         * Configures the pipeline for this handler.
         *
         * @param pipeline the pipeline consumer
         * @return the builder instance
         */
        @This Builder<M> pipeline(Consumer<Pipeline> pipeline);

        /**
         * Finalizes the registration.
         *
         * @return the completed registration
         */
        Registration<M> register();

        interface Initial<M extends Message<? extends MessageBuffer>> extends Sided<M>, Bidirectional<M> {

            /**
             * {@inheritDoc}
             */
            @Override
            @This Initial<M> pipeline(Consumer<Pipeline> pipeline);
        }

        interface Sided<M extends Message<? extends MessageBuffer>> extends Builder<M> {

            /**
             * Registers a clientbound handler.
             */
            @This Sided<M> clientbound(MessageHandler.Sided<M> handler);

            /**
             * Registers a clientbound handler with a priority.
             */
            @This Sided<M> clientbound(MessagePriority priority, MessageHandler.Sided<M> handler);

            /**
             * Registers a serverbound handler.
             */
            @This Sided<M> serverbound(MessageHandler.Sided<M> handler);

            /**
             * Registers a serverbound handler with a priority.
             */
            @This Sided<M> serverbound(MessagePriority priority, MessageHandler.Sided<M> handler);

            /**
             * {@inheritDoc}
             */
            @Override
            @This Sided<M> pipeline(Consumer<Pipeline> pipeline);
        }

        interface Bidirectional<M extends Message<? extends MessageBuffer>> extends Builder<M> {

            /**
             * Registers a bidirectional handler which receives the message and passes
             * through the direction.
             */
            @This Bidirectional<M> bidirectional(MessageHandler<M> handler);

            /**
             * Registers a bidirectional handler with a priority.
             */
            @This Bidirectional<M> bidirectional(MessagePriority priority, MessageHandler<M> handler);

            /**
             * {@inheritDoc}
             */
            @Override
            @This Bidirectional<M> pipeline(Consumer<Pipeline> pipeline);
        }

        /**
         * Pipeline configuration for ordering handlers.
         * <p>
         * Every handler for the same traffic shares one pipeline, across all extensions.
         * Plugin message channels share a pipeline per channel identifier, packet channels
         * per packet. Handlers run in priority order unless placed with
         * {@link #before(String)} or {@link #after(String)}.
         * <p>
         * Every handler has a name, namespaced with the id of the extension that registered
         * it. Set one with {@link #tag(String)}, otherwise one is generated, such as
         * {@code myextension:TextPacket#0}. Tag handlers that cancel, rewrite or consume
         * traffic, so other extensions can reliably order themselves around them; generated
         * names change when an extension adds or reorders its handlers.
         */
        interface Pipeline {

            /**
             * Names this handler in the pipeline.
             * <p>
             * The tag is namespaced with your extension id, so {@code tag("filter")} names this
             * handler {@code myextension:filter}. A tag cannot contain {@code :} or {@code #},
             * and must be unique among your handlers on this pipeline.
             *
             * @param tag the tag to apply
             * @return the pipeline instance
             */
            @This Pipeline tag(String tag);

            /**
             * Places this handler before the named handler.
             * <p>
             * A name without a namespace refers to your own handlers, so {@code before("filter")}
             * means {@code myextension:filter}. Use {@code before("otherextension:filter")} for
             * another extension's handler, or {@code before("otherextension:*")} to run before all
             * of its handlers.
             * <p>
             * Anchors are resolved once every extension has registered its handlers, so
             * registration order does not matter. If no handler matches, for example because the
             * other extension is not installed, this handler is placed by priority instead.
             *
             * @param tag the name of the handler, or {@code namespace:*}, to place before
             * @return the pipeline instance
             */
            @This Pipeline before(String tag);

            /**
             * Places this handler after the named handler.
             * <p>
             * A name without a namespace refers to your own handlers, so {@code after("filter")}
             * means {@code myextension:filter}. Use {@code after("otherextension:filter")} for
             * another extension's handler, or {@code after("otherextension:*")} to run after all
             * of its handlers.
             * <p>
             * Anchors are resolved once every extension has registered its handlers, so
             * registration order does not matter. If no handler matches, for example because the
             * other extension is not installed, this handler is placed by priority instead.
             *
             * @param tag the name of the handler, or {@code namespace:*}, to place after
             * @return the pipeline instance
             */
            @This Pipeline after(String tag);
        }
    }

    /**
     * A completed handler registration.
     *
     * @param <M> the message type
     */
    public interface Registration<M extends Message<? extends MessageBuffer>> {

        /**
         * Gets the name of the registered handler, either from
         * {@link Builder.Pipeline#tag(String)} or generated.
         *
         * @return the namespaced handler name
         */
        String name();
    }

    /**
     * The state of the connection at the time of channel registration.
     * <p>
     * This allows for checking what state the client is in before
     * registering channels, which offers greater flexibility and control
     * for extensions that need to register channels.
     */
    public enum State {
        /**
         * Called when a session is created, as soon as a Bedrock client has connected
         * to Geyser (for NetherNet connections, once signaling has finished) and before
         * any Bedrock packets have been received. This is the earliest point at which
         * channels can be registered, meaning very little to no information about the
         * client is available yet.
         * <p>
         * It is only recommended to listen for this state if you are creating a developer
         * tool such as a packet logger, or creating proxy software where the Geyser instance
         * is not exposed to the public internet. It is assumed that in this scenario, the
         * proxy software has taken all precautions to ensure that the client is not malicious.
         */
        CREATED,
        /**
         * Called when a session is FIRST initialized. The session
         * may lack certain information at this point, such as the Java
         * session information, or verifiable Bedrock client info. This
         * is the earliest point when it is guaranteed a session will have
         * a protocol version.
         */
        INITIALIZED,
        /**
         * Called when a Bedrock session is fully authenticated and has
         * completed the Bedrock login process. At this point, the session
         * will not have yet logged into the Java server, so Java client
         * information will still be unavailable.
         */
        AUTHENTICATED,
        /**
         * Called once a session has logged into the Java server. At this point,
         * the session can be considered fully established, and all information
         * about the client and connection will be available. This is the latest
         * point at which channels can be registered.
         */
        LOGGED_IN
    }
}
