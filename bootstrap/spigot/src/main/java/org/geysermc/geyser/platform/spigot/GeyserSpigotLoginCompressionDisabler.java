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

package org.geysermc.geyser.platform.spigot;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.OptionalInt;

/**
 * Makes the server choose no compression for Geyser clients on 26.4 and above, where the login handler decides on
 * compression once and no longer follows what is removed from the packets.
 * See {@link GeyserSpigotCompressionDisabler} for older versions.
 */
public class GeyserSpigotLoginCompressionDisabler extends ChannelInboundHandlerAdapter {
    static final boolean SUPPORTED;

    private static final Field COMPRESSION_THRESHOLD;
    private static final Method GET_PACKET_LISTENER;

    static {
        Field compressionThreshold = null;
        Method getPacketListener = null;
        try {
            compressionThreshold = Arrays.stream(Class.forName("net.minecraft.server.network.ServerLoginPacketListenerImpl").getDeclaredFields())
                .filter(field -> field.getType() == OptionalInt.class)
                .findFirst()
                .orElseThrow(NoSuchFieldException::new);
            compressionThreshold.setAccessible(true);
            getPacketListener = Class.forName("net.minecraft.network.Connection").getMethod("getPacketListener");
        } catch (ReflectiveOperationException ignored) {
            // Older than 26.4
        }
        COMPRESSION_THRESHOLD = compressionThreshold;
        GET_PACKET_LISTENER = getPacketListener;
        SUPPORTED = getPacketListener != null;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        Object packetListener = GET_PACKET_LISTENER.invoke(ctx.pipeline().get("packet_handler"));
        // True from the first login packet on, which is before the server sends anything based on the threshold
        if (COMPRESSION_THRESHOLD.getDeclaringClass().isInstance(packetListener)) {
            COMPRESSION_THRESHOLD.set(packetListener, OptionalInt.empty());
            ctx.pipeline().remove(this);
        }
        super.channelRead(ctx, msg);
    }
}
