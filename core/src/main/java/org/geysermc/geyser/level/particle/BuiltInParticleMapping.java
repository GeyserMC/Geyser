/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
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
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.LevelEvent;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventGenericPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelEventPacket;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.util.ColorUtils;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.BlockParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.ColorParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.DustColorTransitionParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.DustParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.GeyserBaseParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.GeyserParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.ItemParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.ParticleType;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.SpellParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.TrailParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.VibrationParticleData;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.positionsource.BlockPositionSource;
import org.geysermc.mcprotocollib.protocol.data.game.level.particle.positionsource.EntityPositionSource;

import java.util.List;
import java.util.function.Function;
import java.util.random.RandomGenerator;

final class BuiltInParticleMapping {

    private BuiltInParticleMapping() {}

    private static ParticleMapping.BuiltIn.Simple findSimple(ParticleType type) {
        return switch (type) {
            case BLOCK -> (session, data) -> {
                int blockState = session.getBlockMappings().getBedrockBlockId(((BlockParticleData) data).getBlockState());

                return position -> {
                    LevelEventPacket packet = new LevelEventPacket();
                    packet.setType(LevelEvent.PARTICLE_CRACK_BLOCK);
                    packet.setPosition(position);
                    packet.setData(blockState);
                    return packet;
                };
            };
            case GEYSER, GEYSER_BASE, GEYSER_PLUME, GEYSER_POOF -> (session, particleData) -> {
                // This isn't a perfect translation - GEYSER_PLUME only displays the plume on Java, but does the full Geyser on bedrock, for example

                float waterBlocks = 0.0F;
                if (particleData instanceof GeyserBaseParticleData geyserParticleData) { // GEYSER_BASE, GEYSER_POOF
                    waterBlocks = geyserParticleData.waterBlocks();
                } else if (particleData instanceof GeyserParticleData(int blocks)) { // GEYSER, GEYSER_PLUME
                    waterBlocks = blocks;
                }

                // See https://mcsrc.dev/2/26.3/net/minecraft/client/particle/GeyserPlumeParticle#L42-45
                float plumeHeight = 5.0F * Math.max(1.0F, waterBlocks);
                // Is in seconds
                float lifetime = waterBlocks * 5.0F / 20.0F;

                return position -> ParticleMapping.createParticleEffectPacket(session, geyserParticle(type), position, ParticleHelper.serializeVariables(List.of(
                    ParticleHelper.createVariable("variable.plume_height", ParticleHelper.FLOAT, plumeHeight),
                    ParticleHelper.createVariable("variable.active_time", ParticleHelper.FLOAT, lifetime)
                )));
            };
            case FALLING_DUST -> (session, data) -> {
                int blockState = ((BlockParticleData) data).getBlockState();

                List<Float> color = Registries.PARTICLE_DUST_COLORS.get(blockState);
                List<Float> checkedColor;
                if (color == null || color.size() != 3) {
                    // Unknown block state or invalid colour
                    checkedColor = List.of(1.0F, 1.0F, 1.0F);
                } else {
                    checkedColor = color;
                }

                return position -> ParticleMapping.createParticleEffectPacket(session, "minecraft:falling_dust", position,
                    ParticleHelper.serializeVariable(ParticleHelper.DEFAULT_COLOR_VARIABLE, ParticleHelper.RGB_COLOR, checkedColor));
            };
            case ITEM -> (session, particleData) -> {
                ItemStack javaItem = ((ItemParticleData) particleData).getItemStack();
                ItemData bedrockItem = ItemTranslator.translateToBedrock(session, javaItem);
                int data = bedrockItem.getDefinition().getRuntimeId() << 16 | bedrockItem.getDamage();

                return position -> {
                    LevelEventPacket packet = new LevelEventPacket();
                    packet.setType(org.cloudburstmc.protocol.bedrock.data.ParticleType.ICON_CRACK);
                    packet.setData(data);
                    packet.setPosition(position);
                    return packet;
                };
            };
            // power option might not be possible?
            // INSTANT_EFFECT doesn't exist on bedrock, EFFECT comes closest
            case EFFECT, INSTANT_EFFECT -> (session, data) -> position
                -> ParticleMapping.createParticleEffectPacket(session, "minecraft:mobspell_emitter", position, ParticleHelper.serializeColor(((SpellParticleData) data).getColor()));
            case VIBRATION -> (session, particleData) -> {
                VibrationParticleData data = (VibrationParticleData) particleData;

                Vector3f target;
                // As of Java 26.3, there are only 2 position sources: block and entity.
                if (data.getPositionSource() instanceof BlockPositionSource blockPositionSource) {
                    target = blockPositionSource.getPosition().toFloat().add(0.5f, 0.5f, 0.5f);
                } else if (data.getPositionSource() instanceof EntityPositionSource entityPositionSource) {
                    // As of Java 26.3, vanilla at least doesn't seem to allow entity sources, but we do them anyway, as they are allowed over network
                    // See: https://mcsrc.dev/2/26.3/net/minecraft/core/particles/VibrationParticleOption#L14-15
                    Entity entity = session.getEntityCache().getEntityByJavaId(entityPositionSource.getEntityId());
                    if (entity != null) {
                        target = entity.bedrockPosition().up(entityPositionSource.getYOffset());
                    } else {
                        target = null;
                        session.getGeyser().getLogger().debug("Unable to find entity with Java Id: " + entityPositionSource.getEntityId() + " for vibration particle.");
                    }
                } else {
                    throw new IllegalStateException("Received invalid position source for VIBRATION particle: " + data.getPositionSource().getType());
                }

                return position -> {
                    Vector3f finalTarget = target;
                    if (finalTarget == null) {
                        // Happens when position source was ENTITY and no entity was found
                        finalTarget = position;
                    }

                    LevelEventGenericPacket packet = new LevelEventGenericPacket();
                    packet.setType(LevelEvent.PARTICLE_VIBRATION_SIGNAL);
                    packet.setTag(
                        NbtMap.builder()
                            .putCompound("origin", buildVec3PositionTag(position))
                            .putCompound("target", buildVec3PositionTag(finalTarget)) // There is a way to target an entity but that takes an attachPos instead of a y offset
                            .putFloat("speed", 20f)
                            .putFloat("timeToLive", data.getArrivalTicks() / 20f)
                            .build()
                    );
                    return packet;
                };
            };
            case TINTED_LEAVES -> (session, data) -> position
                -> ParticleMapping.createParticleEffectPacket(session, "minecraft:biome_tinted_leaves_particle", position, ParticleHelper.serializeColor(((ColorParticleData) data).getColor()));
            case TRAIL -> (session, particleData) -> {
                TrailParticleData data = (TrailParticleData) particleData;
                Vector3f target = data.target().toFloat();
                int rgb = data.color();
                float lifetime = Math.max(data.duration(), 1) / 20f;

                return position -> {
                    Vector3f direction = target.sub(position);
                    float distance = direction.length();
                    Vector3f normalized = distance > 0 ? direction.div(distance) : Vector3f.ZERO;

                    return ParticleMapping.createParticleEffectPacket(session, "minecraft:creaking_heart_trail", position, ParticleHelper.serializeVariables(List.of(
                        ParticleHelper.createVariable("variable.direction", ParticleHelper.VECTOR3F, normalized),
                        ParticleHelper.createVariable("variable.color", ParticleHelper.RGB_INT, rgb),
                        ParticleHelper.createVariable("variable.max_lifetime", ParticleHelper.FLOAT, lifetime),
                        ParticleHelper.createVariable("variable.particle_initial_speed", ParticleHelper.FLOAT, distance / lifetime)
                    )));
                };
            };
            case ENCHANT -> (session, data)
                -> position -> ParticleMapping.createParticleEffectPacket(session, "minecraft:enchanting_table_particle", position,
                ParticleHelper.serializeVariable("variable.direction", ParticleHelper.VECTOR3F, Vector3f.ZERO));
            default -> null;
        };
    }

    private static ParticleMapping.BuiltIn findBuiltIn(ParticleType type) {
        return switch (type) {
            case DUST -> (session, data) -> {
                int color = ((DustParticleData) data).getColor();
                float scale = ((DustParticleData) data).getScale();

                return translateDustParticle(session, color, color, scale);
            };
            case DUST_COLOR_TRANSITION -> (session, data) -> {
                int fromColor = ((DustParticleData) data).getColor();
                int toColor = ((DustColorTransitionParticleData) data).getNewColor();
                float scale = ((DustParticleData) data).getScale();

                return translateDustParticle(session, fromColor, toColor, scale);
            };
            default -> findSimple(type);
        };
    }

    static ParticleMapping getOrThrow(ParticleType type) {
        ParticleMapping mapping = findBuiltIn(type);
        if (mapping == null) {
            throw new AssertionError("No built-in mapping exists for particle: " + type);
        }
        return mapping;
    }

    private static String geyserParticle(org.geysermc.mcprotocollib.protocol.data.game.level.particle.ParticleType type) {
        return switch (type) {
            case GEYSER_BASE -> "minecraft:geyser_base";
            case GEYSER, GEYSER_PLUME -> "minecraft:geyser_plume";
            case GEYSER_POOF -> "minecraft:geyser_poof";
            default -> throw new AssertionError(type + " is not a geyser particle");
        };
    }

    private static NbtMap buildVec3PositionTag(Vector3f position) {
        return NbtMap.builder()
            .putString("type", "vec3")
            .putFloat("x", position.getX())
            .putFloat("y", position.getY())
            .putFloat("z", position.getZ())
            .build();
    }

    private static Function<ParticleRandomization, BedrockPacket> translateDustParticle(GeyserSession session, int fromColor, int toColor, float scale) {
        return randomization -> {
            RandomGenerator random = randomization.random();
            // Reference: https://mcsrc.dev/2/26.4.1/net/minecraft/client/particle/DustColorTransitionParticle
            float baseFactor = random.nextFloat() * 0.4F + 0.6F;

            JsonElement variables = ParticleHelper.serializeVariables(List.of(
                createDustColor("variable.geyseropt_from_color", random, fromColor, baseFactor),
                createDustColor("variable.geyseropt_to_color", random, toColor, baseFactor),
                ParticleHelper.createVariable("variable.geyseropt_scale", ParticleHelper.FLOAT, scale)
            ));
            return ParticleMapping.createParticleEffectPacket(session, "minecraft:sculk_sensor_redstone_particle", randomization.position(), variables);
        };
    }

    private static ParticleHelper.Variable<List<Float>> createDustColor(String name, RandomGenerator random, int baseColor, float baseFactor) {
        float red = ColorUtils.argbRed(baseColor) / 255.0F;
        float green = ColorUtils.argbGreen(baseColor) / 255.0F;
        float blue = ColorUtils.argbBlue(baseColor) / 255.0F;

        return ParticleHelper.createVariable(name, ParticleHelper.RGB_COLOR,
            List.of(randomizeDustColor(random, red, baseFactor),
                randomizeDustColor(random, green, baseFactor),
                randomizeDustColor(random, blue, baseFactor)));
    }

    private static float randomizeDustColor(RandomGenerator random, float component, float base) {
        // Reference: https://mcsrc.dev/2/26.4.1/net/minecraft/client/particle/DustParticleBase
        return (random.nextFloat() * 0.2F + 0.8F) * component * base;
    }
}
