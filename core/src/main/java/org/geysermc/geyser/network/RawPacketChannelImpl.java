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

import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.api.network.ProtocolState;
import org.geysermc.geyser.api.network.RawPacketChannel;
import org.geysermc.geyser.api.util.Identifier;

import java.util.Objects;

public class RawPacketChannelImpl extends PacketChannelImpl implements RawPacketChannel {
    private final @Nullable ProtocolState protocolState;
    private final int packetId;

    public RawPacketChannelImpl(@NonNull Identifier identifier, boolean java, @Nullable ProtocolState protocolState, @NonNegative int packetId, @NonNull Class<?> messageType) {
        super(identifier, java, messageType);

        this.protocolState = protocolState;
        this.packetId = packetId;
    }

    public @Nullable ProtocolState protocolState() {
        return this.protocolState;
    }

    @Override
    @NonNegative
    public int packetId() {
        return this.packetId;
    }

    @Override
    public boolean equals(Object o) {
        // Raw packet channels share one pipeline per edition, state and packet ID, whatever message type each extension decodes into
        return o instanceof RawPacketChannelImpl that && that.getClass() == this.getClass() && this.isJava() == that.isJava()
                && this.packetId == that.packetId && this.protocolState == that.protocolState;
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.isJava(), this.packetId, this.protocolState);
    }
}
