/*
 * Copyright (c) 2019-2021 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.platform.mod;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.protocol.login.ClientboundApplyOptionsPacket;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import net.minecraft.network.protocol.login.ConnectionOptionsPacket;

/**
 * Disables the compression packet (and the compression handlers from being added to the pipeline) for Geyser clients
 * that won't be receiving the data over the network.
 * <p>
 * As of 1.8 - 1.17.1, compression is enabled in the Netty pipeline by adding a listener after a packet is written.
 * If we simply "cancel" or don't forward the packet, then the listener is never called.
 */
public class GeyserModCompressionDisabler extends ChannelOutboundHandlerAdapter {

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        // As of 26.4, compression can be enabled by 2 different packets during login phase, both implementing ConnectionOptionsPacket
        if (msg instanceof ConnectionOptionsPacket optionsPacket && ConnectionOptionsPacket.isCompression(optionsPacket.options())) {
            byte options = (byte) (optionsPacket.options() & (~ConnectionOptionsPacket.FLAG_COMPRESSION));
            if (msg instanceof ClientboundApplyOptionsPacket applyOptionsPacket) {
                msg = new ClientboundApplyOptionsPacket(options);
            } else if (msg instanceof ClientboundLoginFinishedPacket loginFinishedPacket) {
                // After this packet compression can never be enabled, so we can safely yeet ourselves away
                msg = new ClientboundLoginFinishedPacket(loginFinishedPacket.gameProfile(), loginFinishedPacket.sessionId(), options);
                ctx.channel().pipeline().remove(this);
            } else {
                throw new UnsupportedOperationException("Don't know how to modify options of " + msg.getClass());
            }
        }
        super.write(ctx, msg, promise);
    }
}
