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
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.Identifier;


/**
 * Represents a network channel associated with an extension.
 */
public class ExtensionNetworkChannel extends BaseNetworkChannel {
    private final Extension extension;
    private final String channel;

    public ExtensionNetworkChannel(@NonNull Extension extension, @NonNull String channel, @NonNull Class<?> messageType) {
        super(messageType);

        this.extension = extension;
        this.channel = channel;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @NonNull
    public Identifier identifier() {
        return Identifier.of(this.extension.description().id(), this.channel);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isPacket() {
        return false;
    }


    @Override
    public String toString() {
        return "ExtensionNetworkChannel{" +
                "extension=" + this.extension.description().id() +
                ", channel='" + this.channel + '\'' +
                ", messageType=" + this.messageType() +
                '}';
    }
}
