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

package org.geysermc.geyser.translator.protocol.java.level;

import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventGenericPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.geysermc.geyser.level.block.property.Properties;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Test;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.mockito.Mockito.*;

class JavaShriekerTest {
    @Test
    void onlyDryShriekersPlaySound() {
        mockContext(() -> {
            var session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            var state = session.getGeyser().getWorldManager().blockAt(session, Vector3i.ZERO);
            doReturn(true, false).when(state).getValue(Properties.WATERLOGGED, false);

            JavaLevelEventTranslator.sendShriek(session, Vector3i.ZERO);
            verify(session).sendUpstreamPacket(any(LevelEventGenericPacket.class));
            verify(session, never()).sendUpstreamPacket(any(LevelSoundEventPacket.class));

            JavaLevelEventTranslator.sendShriek(session, Vector3i.ZERO);
            verify(session, times(2)).sendUpstreamPacket(any(LevelEventGenericPacket.class));
            verify(session).sendUpstreamPacket(any(LevelSoundEventPacket.class));
        });
    }
}
