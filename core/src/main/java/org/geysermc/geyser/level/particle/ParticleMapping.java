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

package org.geysermc.geyser.level.particle;

import com.google.gson.JsonElement;
import net.kyori.adventure.key.Key;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.LevelEventType;
import org.cloudburstmc.protocol.bedrock.data.ParticleType;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.SpawnParticleEffectPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.DimensionUtils;
import org.geysermc.geyser.util.MinecraftKey;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.ParticleData;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

public sealed interface ParticleMapping {

    Optional<ParticleType> particleType();

    Function<ParticleRandomization, BedrockPacket> mapParticle(GeyserSession session, @Nullable ParticleData particleData);

    record IdentifierBased(Key identifier, Optional<ParticleColor> color) implements ParticleMapping {

        @Override
        public Optional<ParticleType> particleType() {
            try {
                // Most particle types should match
                return Optional.of(ParticleType.valueOf(identifier.value().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        }

        @Override
        public Function<ParticleRandomization, BedrockPacket> mapParticle(GeyserSession session, @Nullable ParticleData particleData) {
            return randomization -> {
                if (color.isEmpty()) {
                    return ParticleMapping.createParticleEffectPacket(session, identifier.toString(), randomization.position());
                }
                ParticleColor colorSettings = color.orElseThrow();
                return ParticleMapping.createParticleEffectPacket(session, identifier.toString(), randomization.position(),
                    ParticleHelper.serializeVariable(colorSettings.variable(), ParticleHelper.RGB_INT, colorSettings.apply(randomization)));
            };
        }
    }

    record LevelEventTypeBased(LevelEventType event) implements ParticleMapping {

        @Override
        public Optional<ParticleType> particleType() {
            if (event instanceof ParticleType type) {
                return Optional.of(type);
            }
            return Optional.empty();
        }

        @Override
        public Function<ParticleRandomization, BedrockPacket> mapParticle(GeyserSession session, @Nullable ParticleData particleData) {
            return randomization -> {
                LevelEventPacket packet = new LevelEventPacket();
                packet.setType(event);
                packet.setPosition(randomization.position());
                return packet;
            };
        }
    }

    @FunctionalInterface
    non-sealed interface BuiltIn extends ParticleMapping {

        @Override
        default Optional<ParticleType> particleType() {
            return Optional.empty();
        }

        // Simpler signature for mappings that don't depend on randomization
        @FunctionalInterface
        interface Simple extends BuiltIn {

            @Override
            default Function<ParticleRandomization, BedrockPacket> mapParticle(GeyserSession session, @Nullable ParticleData particleData) {
                return randomization -> map(session, particleData).apply(randomization.position());
            }

            Function<Vector3f, BedrockPacket> map(GeyserSession session, @Nullable ParticleData particleData);
        }
    }

    static ParticleMapping ofIdentifier(String identifier, Optional<ParticleColor> color) {
        return new IdentifierBased(MinecraftKey.key(identifier), color);
    }

    static ParticleMapping ofEvent(LevelEventType event) {
        return new LevelEventTypeBased(event);
    }

    static ParticleMapping builtIn(org.geysermc.mcprotocollib.protocol.data.game.level.particle.ParticleType type) {
        return BuiltInParticleMapping.getOrThrow(type);
    }

    static SpawnParticleEffectPacket createParticleEffectPacket(GeyserSession session, String particle, Vector3f position) {
        return createParticleEffectPacket(session, particle, position, Optional.empty());
    }

    static SpawnParticleEffectPacket createParticleEffectPacket(GeyserSession session, String particle, Vector3f position,
                                                                JsonElement json) {
        return createParticleEffectPacket(session, particle, position, Optional.of(json.toString()));
    }

    static SpawnParticleEffectPacket createParticleEffectPacket(GeyserSession session, String particle, Vector3f position,
                                                                Optional<String> json) {
        SpawnParticleEffectPacket packet = new SpawnParticleEffectPacket();
        packet.setIdentifier(particle);
        packet.setDimensionId(DimensionUtils.javaToBedrock(session));
        packet.setPosition(position);
        packet.setMolangVariablesJson(json);
        return packet;
    }
}
