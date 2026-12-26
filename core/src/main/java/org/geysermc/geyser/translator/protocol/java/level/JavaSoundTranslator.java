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

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.ParticleType;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.util.SoundUtils;
import org.geysermc.mcprotocollib.protocol.data.game.level.sound.BuiltinSound;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundSoundPacket;

@Translator(packet = ClientboundSoundPacket.class)
public class JavaSoundTranslator extends PacketTranslator<ClientboundSoundPacket> {

    @Override
    public void translate(GeyserSession session, ClientboundSoundPacket packet) {
        Vector3f position = Vector3f.from(packet.getX(), packet.getY(), packet.getZ());
        var sound = SoundUtils.translatePlaySound(SoundUtils.getKey(packet.getSound()), position, packet.getVolume(), packet.getPitch());
        session.getSoundCache().record(packet.getCategory(), sound.getSound());
        session.sendUpstreamPacket(sound);

        // A brushing player's own dust is client-side on Java and never sent over the network, and
        // the server only sends the recurring brush sound for other players' strokes. That makes
        // this sound the one signal an observer gets, so pair it with the dust Java observers
        // create locally. Registry identity rather than name, so /playsound cannot fake a stroke.
        // https://github.com/GeyserMC/Geyser/issues/3844
        if (packet.getSound() == BuiltinSound.ITEM_BRUSH_BRUSHING_GENERIC
                || packet.getSound() == BuiltinSound.ITEM_BRUSH_BRUSHING_SAND
                || packet.getSound() == BuiltinSound.ITEM_BRUSH_BRUSHING_GRAVEL) {
            LevelEventPacket dustPacket = new LevelEventPacket();
            dustPacket.setType(ParticleType.BRUSH_DUST);
            dustPacket.setPosition(position);
            dustPacket.setData(0);
            session.sendUpstreamPacket(dustPacket);
        }
    }
}
