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
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.network.message.MessageBuffer;
import org.geysermc.geyser.api.network.message.MessageFactory;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.network.BaseNetworkChannel;

import java.util.Objects;

/**
 * One message of a {@link ClientProtocolImpl}.
 */
public class ClientMessageChannel extends BaseNetworkChannel {
    private final ClientProtocolImpl protocol;
    private final int id;
    private final @Nullable MessageFactory<MessageBuffer, ?> factory;

    ClientMessageChannel(@NonNull ClientProtocolImpl protocol, int id, @NonNull Class<?> messageType, @Nullable MessageFactory<MessageBuffer, ?> factory) {
        super(messageType);

        this.protocol = protocol;
        this.id = id;
        this.factory = factory;
    }

    @Override
    @NonNull
    public Identifier identifier() {
        return Identifier.of(this.namespace(), "client_message_" + this.id);
    }

    @Override
    public boolean isPacket() {
        return true;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ClientMessageChannel that && this.id == that.id && this.namespace().equals(that.namespace());
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.namespace(), this.id);
    }

    @NonNull
    public String namespace() {
        return this.protocol.namespace();
    }

    public int id() {
        return this.id;
    }

    @SuppressWarnings("unchecked")
    public <M extends Message.Simple> @Nullable MessageFactory<MessageBuffer, M> factory() {
        return (MessageFactory<MessageBuffer, M>) this.factory;
    }
}
