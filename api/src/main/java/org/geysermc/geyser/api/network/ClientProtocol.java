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

package org.geysermc.geyser.api.network;

import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.bedrock.client.ClientData;
import org.geysermc.geyser.api.event.bedrock.SessionDefineNetworkChannelsEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageFactory;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.jetbrains.annotations.ApiStatus;

/**
 * Represents the messages of one namespace that can be exchanged
 * with custom Bedrock clients.
 * <p>
 * A client can only receive and send these messages if it has a capability in
 * the same namespace, see {@link ClientData#capabilities()}.
 * <p>
 * For example, inside an extension, with 'this' being the extension instance:
 * <pre>
 * {@code
 *     private final ClientProtocol protocol = ClientProtocol.builder(this)
 *             .message(0, WaypointMessage.class)
 *             .message(1, CreateWaypointMessage.class, CreateWaypointMessage::new)
 *             .build();
 * }
 * </pre>
 *
 * Messages are sent with {@link Network#send(ClientProtocol, Message.Simple)}, and handled
 * with {@link SessionDefineNetworkChannelsEvent#define(ClientProtocol, Class)}.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public interface ClientProtocol {

    /**
     * Gets the namespace of this protocol.
     *
     * @return the namespace of this protocol
     */
    String namespace();

    /**
     * Creates a builder for a protocol that uses the ID of the
     * extension as namespace.
     *
     * @param extension the extension that defines the protocol
     * @return a new builder
     */
    static Builder builder(Extension extension) {
        return GeyserApi.api().provider(Builder.class, extension);
    }

    /**
     * Creates a builder for a protocol that is defined by
     * someone else, such as the client.
     *
     * @param namespace the namespace of the protocol
     * @return a new builder
     */
    static Builder builder(String namespace) {
        return GeyserApi.api().provider(Builder.class, namespace);
    }

    /**
     * Builder for {@link ClientProtocol}.
     */
    interface Builder extends GenericBuilder<ClientProtocol> {

        /**
         * Adds a message that can only be sent to the client.
         *
         * @param id the ID of the message
         * @param type the class of the message
         * @param <M> the type of the message
         * @return the builder instance
         */
        @This
        <M extends Message.Simple> Builder message(@NonNegative int id, Class<M> type);

        /**
         * Adds a message that can also be read. This is needed to receive
         * it from the client, or to add any handler for it.
         *
         * @param id the ID of the message
         * @param type the class of the message
         * @param factory the factory used to create the message from the buffer
         * @param <M> the type of the message
         * @return the builder instance
         */
        @This
        <M extends Message.Simple> Builder message(@NonNegative int id, Class<M> type, MessageFactory<MessageBuffer, M> factory);

        /**
         * Builds the protocol.
         *
         * @return the protocol
         */
        @Override
        ClientProtocol build();
    }
}
