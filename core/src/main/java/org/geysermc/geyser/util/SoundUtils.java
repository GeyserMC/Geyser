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

package org.geysermc.geyser.util;

import net.kyori.adventure.key.Key;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.sound.SoundAttachOptions;
import org.cloudburstmc.protocol.bedrock.packet.PlaySoundPacket;
import org.cloudburstmc.protocol.bedrock.packet.StopSoundPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.type.SoundMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.level.sound.Sound;

import java.util.Optional;

public final class SoundUtils {

    public static Key getKey(Sound javaSound) {
        return MinecraftKey.key(javaSound.getName());
    }

    public static StopSoundPacket stopAllSounds() {
        StopSoundPacket stopSoundPacket = new StopSoundPacket();
        stopSoundPacket.setStoppingAllSound(true);
        stopSoundPacket.setSoundName("");
        return stopSoundPacket;
    }

    public static SoundMapping translateSoundEvent(Key javaIdentifier) {
        SoundMapping mapping = Registries.SOUNDS.get(javaIdentifier);
        if (mapping == null) {
            // no mapping
            GeyserImpl.getInstance().getLogger().debug("[PlaySound] Defaulting to sound server gave us for " + javaIdentifier);
            return new SoundMapping(javaIdentifier);
        }
        return mapping;
    }

    /**
     * Translates a Java Custom or Builtin Sound to its Bedrock equivalent
     *
     * @param javaIdentifier the sound to translate
     * @param position the position to play the sound at
     * @return a Bedrock sound
     */
    public static PlaySoundPacket translatePlaySound(Key javaIdentifier, Vector3f position, float volume, float pitch) {
        SoundMapping soundMapping = translateSoundEvent(javaIdentifier);
        PlaySoundPacket playSoundPacket = new PlaySoundPacket();
        playSoundPacket.setSound(soundMapping.sound());
        playSoundPacket.setPosition(position);
        playSoundPacket.setVolume(volume * soundMapping.volume());
        playSoundPacket.setPitch(pitch * soundMapping.pitch());
        return playSoundPacket;
    }

    /**
     * Translates a Java Custom or Builtin Sound to its Bedrock equivalent
     *
     * @param javaIdentifier the sound to translate
     * @param entity the entity to play the sound at
     * @return a Bedrock sound
     */
    public static PlaySoundPacket translatePlaySound(Key javaIdentifier, Entity entity, float volume, float pitch) {
        SoundMapping soundMapping = translateSoundEvent(javaIdentifier);
        PlaySoundPacket playSoundPacket = new PlaySoundPacket();
        playSoundPacket.setSound(soundMapping.sound());
        playSoundPacket.setPosition(entity.bedrockPosition());
        playSoundPacket.setVolume(volume * soundMapping.volume());
        playSoundPacket.setPitch(pitch * soundMapping.pitch());
        playSoundPacket.setSoundAttachOptions(new SoundAttachOptions(entity.geyserId()));
        return playSoundPacket;
    }

    /**
     * Translates and plays a Java sound event for a {@link GeyserSession}.
     *
     * @param session the Bedrock client session.
     * @param javaSound the builtin sound to play
     * @param entity the entity
     * @param pitch the pitch
     */
    public static void playSound(GeyserSession session, Sound javaSound, Entity entity, float volume, float pitch) {
        playSound(session, getKey(javaSound), entity, volume, pitch);
    }

    public static void playSound(GeyserSession session, Key javaSound, Entity entity, float volume, float pitch) {
        session.sendUpstreamPacket(translatePlaySound(javaSound, entity, volume, pitch));
    }

    /**
     * Translates and plays a Java sound event for a {@link GeyserSession}.
     *
     * @param session the Bedrock client session.
     * @param javaSound the builtin sound to play
     * @param position the position
     * @param pitch the pitch
     */
    public static void playSound(GeyserSession session, Sound javaSound, Vector3f position, float volume, float pitch) {
        playSound(session, getKey(javaSound), position, volume, pitch);
    }

    public static void playSound(GeyserSession session, Key javaSound, Vector3f position, float volume, float pitch) {
        session.sendUpstreamPacket(translatePlaySound(javaSound, position, volume, pitch));
    }

    public static Optional<Key> readSoundEvent(NbtMap data, String context) {
        Object soundEventObject = data.get("sound_event");
        String soundEvent;
        if (soundEventObject instanceof NbtMap map) {
            soundEvent = map.getString("sound_id");
        } else if (soundEventObject instanceof String string) {
            soundEvent = string;
        } else {
            GeyserImpl.getInstance().getLogger().debug("Sound event for " + context + " was of an unexpected type! Expected string or NBT map, got " + soundEventObject);
            return Optional.empty();
        }
        return Optional.of(MinecraftKey.key(soundEvent));
    }

    private SoundUtils() {
    }
}
