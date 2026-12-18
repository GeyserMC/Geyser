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

package org.geysermc.geyser.biome.custom;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtList;
import org.geysermc.geyser.api.biome.custom.CustomBiomeAppearance;
import org.geysermc.geyser.api.biome.custom.CustomBiomeDefinition;
import org.geysermc.geyser.api.biome.custom.CustomBiomePrecipitation;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

public class CustomBiomeDefinitionTest {

    @Test
    void validatesDefinitionInputs() {
        GeyserMockContext.mockContext(() -> {
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("minecraft:plains")).build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("my_datapack:cave/deep_caves")).build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("geyser_auto:abc123")).build());

            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("test:biome")).tag("Uppercase").build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("test:biome")).tag("minecraft:cold").build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("test:biome")).tag(":").build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("test:biome")).tag("a:b:c").build());
            assertThrows(NullPointerException.class, () -> CustomBiomeDefinition.builder(Identifier.of("test:biome")).tag(null));

            // The catalogue is immutable after registration, which only holds for values
            // created through the API builders
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeDefinition.builder(Identifier.of("test:biome"))
                .appearance(mock(CustomBiomeAppearance.class)).build());

            CustomBiomeDefinition definition = CustomBiomeDefinition.builder(Identifier.of("test:biome"))
                .tag("cold").tag("animal").tag("monster")
                .build();
            // Tag order must not depend on insertion order
            assertEquals(List.of("animal", "cold", "monster"), List.copyOf(definition.tags()));
        });
    }

    @Test
    void derivesBedrockIdentifier() {
        GeyserMockContext.mockContext(() -> {
            assertEquals(Identifier.of("test:biome"),
                CustomBiomeDefinition.derivedBuilder(Identifier.of("test:biome")).build().bedrockIdentifier());

            Identifier derived = CustomBiomeDefinition.derivedBuilder(Identifier.of("my_datapack:cave/deep_caves")).build().bedrockIdentifier();
            assertEquals("geyser_auto", derived.namespace());
            assertEquals(32, derived.path().length());
        });
    }

    @Test
    void validatesAppearance() {
        GeyserMockContext.mockContext(() -> {
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeAppearance.builder().build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeAppearance.builder().waterSurfaceOpacity(1.5F).build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeAppearance.builder().waterFogEndDistance(-1.0F).build());
            assertThrows(IllegalArgumentException.class, () -> CustomBiomePrecipitation.of(CustomBiomePrecipitation.ASH, -0.5F));
            assertThrows(IllegalArgumentException.class, () -> CustomBiomePrecipitation.of(Identifier.of("minecraft", "dust"), 1.0F));
            assertThrows(IllegalArgumentException.class, () -> CustomBiomePrecipitation.of(Identifier.of("test", "ash"), 1.0F));
            assertThrows(NullPointerException.class, () -> CustomBiomeAppearance.builder().skyColor(null));
            assertThrows(IllegalArgumentException.class, () -> CustomBiomeAppearance.builder()
                .precipitation(mock(CustomBiomePrecipitation.class)).build());

            // Vanilla basalt deltas use a white ash density of 2.0; it must be accepted
            assertEquals(2.0F, CustomBiomePrecipitation.of(CustomBiomePrecipitation.WHITE_ASH, 2.0F).density());
            // A water fog color does not require an end distance
            assertEquals(new Color(0x050533), CustomBiomeAppearance.builder().waterFogColor(new Color(0x050533)).build().waterFogColor());

            // Appearance colors are RGB only, so alpha must not affect equality
            CustomBiomeAppearance opaque = CustomBiomeAppearance.builder().skyColor(new Color(0x78a7ff)).build();
            assertEquals(opaque, CustomBiomeAppearance.builder().skyColor(new Color(0x78, 0xa7, 0xff, 0x12)).build());
            assertEquals(new Color(0x40a7ff), CustomBiomeAppearance.builder()
                .skyColor(new Color(0x40, 0xa7, 0xff, 0x78)).build().skyColor());
        });
    }

    @Test
    void readsAppearanceFromJavaBiome() {
        NbtMap data = NbtMap.builder()
            .putCompound("effects", NbtMap.builder()
                .putString("water_color", "#3f76e4")
                .putString("grass_color", "#112233")
                .putString("foliage_color", "green")
                .build())
            .putCompound("attributes", NbtMap.builder()
                .putString("minecraft:visual/sky_color", "#78a7ff")
                // Modifiers have no fixed result to translate
                .putCompound("minecraft:visual/fog_color", NbtMap.builder()
                    .putString("modifier", "multiply")
                    .putString("argument", "#ffffff")
                    .build())
                .putFloat("minecraft:visual/water_fog_end_distance", 24.0F)
                // Java reads a name without a namespace as a minecraft one
                .putString("visual/water_fog_color", "#050533")
                .build())
            .build();

        CustomBiomeAppearance appearance = GeyserCustomBiomeAppearance.fromJavaBiome(data);
        assertEquals(new Color(0x3f76e4), appearance.waterSurfaceColor());
        assertEquals(new Color(0x112233), appearance.grassColor());
        assertNull(appearance.foliageColor());
        assertEquals(new Color(0x78a7ff), appearance.skyColor());
        assertNull(appearance.fogColor());
        assertEquals(24.0F, appearance.waterFogEndDistance());
        assertEquals(new Color(0x050533), appearance.waterFogColor());

        assertNull(GeyserCustomBiomeAppearance.fromJavaBiome(NbtMap.EMPTY));
    }

    @Test
    void translatesAmbientParticles() {
        GeyserMockContext.mockContext(() -> {
            // Vanilla Java biomes give vanilla Bedrock densities
            assertPrecipitation(CustomBiomePrecipitation.RED_SPORES, 0.25F, particles("minecraft:crimson_spore", 0.025F, "append"));
            assertPrecipitation(CustomBiomePrecipitation.BLUE_SPORES, 0.25F, particles("minecraft:warped_spore", 0.01428F, "append"));
            assertPrecipitation(CustomBiomePrecipitation.WHITE_ASH, 2.0F, particles("minecraft:white_ash", 0.118093334F, "append"));
            assertPrecipitation(CustomBiomePrecipitation.ASH, 0.05F, particles("minecraft:ash", 0.00625F, null));

            // Particles Bedrock can't show, and modifiers without a fixed list, are left out
            assertNull(GeyserCustomBiomeAppearance.fromJavaBiome(particles("minecraft:dust", 0.1F, "append")));
            assertNull(GeyserCustomBiomeAppearance.fromJavaBiome(particles("minecraft:ash", 0.1F, "multiply")));
        });
    }

    private static void assertPrecipitation(Identifier type, float density, NbtMap data) {
        CustomBiomePrecipitation precipitation = GeyserCustomBiomeAppearance.fromJavaBiome(data).precipitation();
        assertEquals(type, precipitation.type());
        assertEquals(density, precipitation.density(), 1.0E-5F);
    }

    // Plain list when modifier is null, else {argument, modifier} like vanilla
    private static NbtMap particles(String type, float probability, String modifier) {
        NbtList<NbtMap> list = new NbtList<>(NbtType.COMPOUND, NbtMap.builder()
            .putCompound("particle", NbtMap.builder().putString("type", type).build())
            .putFloat("probability", probability)
            .build());
        NbtMapBuilder attributes = NbtMap.builder();
        if (modifier == null) {
            attributes.putList("minecraft:visual/ambient_particles", NbtType.COMPOUND, list);
        } else {
            attributes.putCompound("minecraft:visual/ambient_particles", NbtMap.builder()
                .putList("argument", NbtType.COMPOUND, list)
                .putString("modifier", modifier)
                .build());
        }
        return NbtMap.builder().putCompound("attributes", attributes.build()).build();
    }
}
