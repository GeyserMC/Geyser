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

import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventGenericPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.SoundUtils;
import org.geysermc.mcprotocollib.protocol.data.game.level.sound.Sound;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundExplodePacket;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class JavaExplodeTranslatorTest {
    @Test
    void soundIsIndependentOfTheExplosionParticle() {
        var session = mock(GeyserSession.class);
        var packet = mock(ClientboundExplodePacket.class);
        when(packet.getCenter()).thenReturn(Vector3d.ZERO);
        var translator = new JavaExplodeTranslator();
        try (var sounds = mockStatic(SoundUtils.class)) {
            translator.translate(session, packet);
            verify(session).sendUpstreamPacket(any(LevelEventGenericPacket.class));
            sounds.verifyNoInteractions();

            Sound sound = mock(Sound.class);
            when(packet.getExplosionSound()).thenReturn(sound);
            translator.translate(session, packet);
            sounds.verify(() -> SoundUtils.playSound(eq(session), eq(sound), eq(Vector3f.ZERO), eq(4f), anyFloat()));
        }
    }
}
