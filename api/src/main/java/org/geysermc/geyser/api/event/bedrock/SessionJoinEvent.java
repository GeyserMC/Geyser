/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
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

import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.connection.ConnectionEvent;

import java.net.SocketAddress;

/**
 * Called when Geyser session connected to a Java remote server and is in a play-ready state.
 * @since 2.1.1
 */
public final class SessionJoinEvent extends ConnectionEvent {
    private final @Nullable ConnectionInfo connectionInfo;

    public SessionJoinEvent(GeyserConnection connection) {
        this(connection, null);
    }

    public SessionJoinEvent(GeyserConnection connection, @Nullable ConnectionInfo connectionInfo) {
        super(connection);
        this.connectionInfo = connectionInfo;
    }

    /**
     * Returns the Bedrock transport endpoints as observed when the player finished joining.
     */
    public @Nullable ConnectionInfo connectionInfo() {
        return connectionInfo;
    }

    /**
     * @param transport Bedrock transport used by the player
     * @param listenerAddress local address of the accepting listener, when available.
     *                        For NetherNet this identifies the listener independently of the selected ICE path.
     * @param peerAddress remote address reported by the transport, when available.
     *                    This can be a proxy address.
     */
    public record ConnectionInfo(Transport transport, @Nullable SocketAddress listenerAddress,
                                 @Nullable SocketAddress peerAddress) {
    }

    public enum Transport {
        RAKNET,
        NETHERNET
    }
}
