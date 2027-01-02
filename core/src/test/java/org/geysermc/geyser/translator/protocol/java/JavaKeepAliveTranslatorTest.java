/*
 * Copyright (c) 2027 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.protocol.java;

import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundKeepAlivePacket;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.*;

class JavaKeepAliveTranslatorTest {
    private final GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
    private final JavaKeepAliveTranslator translator = new JavaKeepAliveTranslator();

    @Test
    void configurationRepliesBeforeTheBedrockRoundTrip() {
        when(session.getGeyser().config().gameplay().forwardPlayerPing()).thenReturn(true);
        when(session.getDownstream().isState(ProtocolState.CONFIGURATION)).thenReturn(true);
        translator.translate(session, new ClientboundKeepAlivePacket(42L));
        verify(session).sendDownstreamConfigurationPacket(new ServerboundKeepAlivePacket(42L));
        verify(session, never()).sendNetworkLatencyStackPacket(anyLong(), anyBoolean(), any());
    }

    @Test
    void gameplayStillWaitsForTheBedrockRoundTrip() {
        when(session.getGeyser().config().gameplay().forwardPlayerPing()).thenReturn(true);
        translator.translate(session, new ClientboundKeepAlivePacket(42L));
        ArgumentCaptor<Runnable> reply = ArgumentCaptor.forClass(Runnable.class);
        verify(session).sendNetworkLatencyStackPacket(eq(42L), eq(false), reply.capture());
        verify(session, never()).sendDownstreamPacket(any());
        reply.getValue().run();
        verify(session).sendDownstreamPacket(new ServerboundKeepAlivePacket(42L));
    }
}
