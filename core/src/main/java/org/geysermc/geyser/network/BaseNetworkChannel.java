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

import org.checkerframework.checker.nullness.qual.NonNull;
import org.geysermc.geyser.api.network.NetworkChannel;

public abstract class BaseNetworkChannel implements NetworkChannel {
    private final Class<?> messageType;

    public BaseNetworkChannel(Class<?> messageType) {
        this.messageType = messageType;
    }

    /**
     * Gets the type of message this channel handles.
     *
     * @return the message type
     */
    @NonNull
    public Class<?> messageType() {
        return messageType;
    }

    // Plugin channels share one pipeline per identifier, whichever extension or message type defined them
    @Override
    public boolean equals(Object o) {
        return o instanceof BaseNetworkChannel that && !this.isPacket() && !that.isPacket()
                && this.identifier().toString().equals(that.identifier().toString());
    }

    @Override
    public int hashCode() {
        return this.identifier().toString().hashCode();
    }
}
