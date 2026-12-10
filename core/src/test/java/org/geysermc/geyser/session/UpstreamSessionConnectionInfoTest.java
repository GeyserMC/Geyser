/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.session;

import io.netty.channel.Channel;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannel;
import org.cloudburstmc.protocol.bedrock.BedrockPeer;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.geysermc.geyser.api.event.bedrock.SessionJoinEvent;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UpstreamSessionConnectionInfoTest {
    @Test
    void netherNetReportsItsAcceptingListenerRatherThanTheMediaEndpoint() {
        NetherNetChannel channel = mock(NetherNetChannel.class);
        Channel listener = mock(Channel.class);
        InetSocketAddress signaling = new InetSocketAddress("127.0.0.1", 19134);
        InetSocketAddress media = new InetSocketAddress("127.0.0.1", 19135);
        when(channel.parent()).thenReturn(listener);
        when(channel.localAddress()).thenReturn(media);
        when(listener.localAddress()).thenReturn(signaling);

        SessionJoinEvent.ConnectionInfo info = session(channel).connectionInfo();
        assertEquals(SessionJoinEvent.Transport.NETHERNET, info.transport());
        assertEquals(signaling, info.listenerAddress());
    }

    @Test
    void rakNetPreservesThePeerPortOfTheJoinedConnection() {
        Channel channel = mock(Channel.class);
        InetSocketAddress peer = new InetSocketAddress("192.0.2.10", 48732);
        when(channel.remoteAddress()).thenReturn(peer);

        SessionJoinEvent.ConnectionInfo info = session(channel).connectionInfo();
        assertEquals(SessionJoinEvent.Transport.RAKNET, info.transport());
        assertEquals(peer, info.peerAddress());
    }

    private static UpstreamSession session(Channel channel) {
        BedrockPeer peer = mock(BedrockPeer.class);
        BedrockServerSession session = mock(BedrockServerSession.class);
        when(peer.getChannel()).thenReturn(channel);
        when(session.getPeer()).thenReturn(peer);
        return new UpstreamSession(session);
    }
}
