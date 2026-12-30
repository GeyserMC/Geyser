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
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.api.network.ClientProtocol;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public final class ClientProtocolImpl implements ClientProtocol {
    private final Supplier<String> namespace;
    private final Map<Class<?>, ClientMessageChannel> channels = new HashMap<>();

    private ClientProtocolImpl(Supplier<String> namespace) {
        this.namespace = namespace;
    }

    @Override
    @NonNull
    public String namespace() {
        return this.namespace.get();
    }

    @NonNull
    public ClientMessageChannel channel(@NonNull Class<?> messageType) {
        ClientMessageChannel channel = this.channels.get(messageType);
        if (channel == null) {
            throw new IllegalArgumentException(messageType.getName() + " is not a message of client protocol '" + this.namespace() + "'");
        }

        return channel;
    }

    public static final class Builder implements ClientProtocol.Builder {
        private final Supplier<String> namespace;
        private final Map<Integer, MessageEntry> messages = new HashMap<>();

        public Builder(@NonNull Supplier<String> namespace) {
            this.namespace = namespace;
        }

        @Override
        public <M extends Message.Simple> ClientProtocol.@NonNull Builder message(int id, @NonNull Class<M> type) {
            return this.addMessage(id, type, null);
        }

        @Override
        public <M extends Message.Simple> ClientProtocol.@NonNull Builder message(int id, @NonNull Class<M> type, @NonNull MessageFactory<MessageBuffer, M> factory) {
            return this.addMessage(id, type, Objects.requireNonNull(factory, "factory"));
        }

        @Override
        @NonNull
        public ClientProtocol build() {
            ClientProtocolImpl protocol = new ClientProtocolImpl(this.namespace);
            this.messages.forEach((id, message) -> {
                ClientMessageChannel channel = new ClientMessageChannel(protocol, id, message.type(), message.factory());
                if (protocol.channels.put(message.type(), channel) != null) {
                    throw new IllegalArgumentException(message.type().getName() + " is used by more than one message");
                }
            });

            return protocol;
        }

        private Builder addMessage(int id, Class<?> type, @Nullable MessageFactory<MessageBuffer, ?> factory) {
            Objects.requireNonNull(type, "type");
            if (id < 0) {
                throw new IllegalArgumentException("Message ID cannot be negative: " + id);
            }

            if (this.messages.putIfAbsent(id, new MessageEntry(type, factory)) != null) {
                throw new IllegalArgumentException("Message ID " + id + " is used by more than one message");
            }

            return this;
        }

        private record MessageEntry(Class<?> type, @Nullable MessageFactory<MessageBuffer, ?> factory) {
        }
    }
}
