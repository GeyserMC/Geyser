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

package org.geysermc.geyser.translator.protocol.bedrock;

import io.netty.buffer.Unpooled;
import org.cloudburstmc.protocol.bedrock.codec.v407.Bedrock_v407;
import org.cloudburstmc.protocol.bedrock.codec.v407.serializer.PositionTrackingDBServerBroadcastSerializer_v407;
import org.cloudburstmc.protocol.bedrock.packet.PositionTrackingDBClientRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.PositionTrackingDBServerBroadcastPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.LodestoneCache;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BedrockPositionTrackingDBClientRequestTranslatorTest {
    @Test
    void missingTargetProducesEncodableNotFoundResponse() {
        var session = mock(GeyserSession.class);
        when(session.getLodestoneCache()).thenReturn(new LodestoneCache());
        var request = new PositionTrackingDBClientRequestPacket();
        request.setAction(PositionTrackingDBClientRequestPacket.Action.QUERY);
        request.setTrackingId(48);

        new BedrockPositionTrackingDBClientRequestTranslator().translate(session, request);

        var response = ArgumentCaptor.forClass(PositionTrackingDBServerBroadcastPacket.class);
        verify(session).sendUpstreamPacket(response.capture());
        assertEquals(PositionTrackingDBServerBroadcastPacket.Action.NOT_FOUND, response.getValue().getAction());
        assertEquals(request.getTrackingId(), response.getValue().getTrackingId());
        var buffer = Unpooled.buffer();
        try {
            assertDoesNotThrow(() -> PositionTrackingDBServerBroadcastSerializer_v407.INSTANCE.serialize(
                    buffer, Bedrock_v407.CODEC.createHelper(), response.getValue()));
        } finally {
            buffer.release();
        }
    }
}
