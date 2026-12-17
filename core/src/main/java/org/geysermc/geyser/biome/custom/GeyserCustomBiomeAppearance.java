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

import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.api.biome.custom.CustomBiomeAppearance;
import org.geysermc.geyser.api.biome.custom.CustomBiomePrecipitation;
import org.geysermc.geyser.api.util.Identifier;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

@EqualsAndHashCode
@ToString
public final class GeyserCustomBiomeAppearance implements CustomBiomeAppearance {
    // Java particle probability to Bedrock density, taken from the vanilla Nether biomes on both editions
    private static final Map<String, ParticleMapping> AMBIENT_PARTICLES = Map.of(
        "minecraft:ash", new ParticleMapping(CustomBiomePrecipitation.Type.ASH, 0.05F / 0.00625F),
        "minecraft:white_ash", new ParticleMapping(CustomBiomePrecipitation.Type.WHITE_ASH, 2.0F / 0.118093334F),
        "minecraft:crimson_spore", new ParticleMapping(CustomBiomePrecipitation.Type.RED_SPORES, 0.25F / 0.025F),
        "minecraft:warped_spore", new ParticleMapping(CustomBiomePrecipitation.Type.BLUE_SPORES, 0.25F / 0.01428F));

    private final @Nullable Color skyColor;
    private final @Nullable Color fogColor;
    private final @Nullable Color waterSurfaceColor;
    private final @Nullable Float waterSurfaceOpacity;
    private final @Nullable Color waterFogColor;
    private final @Nullable Float waterFogEndDistance;
    private final @Nullable Color grassColor;
    private final @Nullable Color foliageColor;
    private final @Nullable Color dryFoliageColor;
    private final @Nullable CustomBiomePrecipitation precipitation;

    private GeyserCustomBiomeAppearance(Builder builder) {
        this.skyColor = rgb(builder.skyColor);
        this.fogColor = rgb(builder.fogColor);
        this.waterSurfaceColor = rgb(builder.waterSurfaceColor);
        this.waterSurfaceOpacity = builder.waterSurfaceOpacity;
        this.waterFogColor = rgb(builder.waterFogColor);
        this.waterFogEndDistance = builder.waterFogEndDistance;
        this.grassColor = rgb(builder.grassColor);
        this.foliageColor = rgb(builder.foliageColor);
        this.dryFoliageColor = rgb(builder.dryFoliageColor);
        this.precipitation = builder.precipitation;
    }

    // Appearance colors are RGB only; snapshot them without alpha so it can't affect equality
    private static @Nullable Color rgb(@Nullable Color color) {
        return color == null ? null : new Color(color.getRGB() & 0xFFFFFF);
    }

    /**
     * Reads the appearance of a Java biome from its registry data, using the same
     * {@code effects} and {@code attributes} keys a biome mappings file does. Values that
     * aren't plain, such as attribute modifiers, are skipped, except for ambient particles.
     *
     * @return the appearance, or null when the biome sets none of the values
     */
    public static @Nullable CustomBiomeAppearance fromJavaBiome(NbtMap data) {
        Builder builder = new Builder();
        NbtMap effects = data.getCompound("effects");
        builder.waterSurfaceColor = color(effects.get("water_color"));
        builder.grassColor = color(effects.get("grass_color"));
        builder.foliageColor = color(effects.get("foliage_color"));
        builder.dryFoliageColor = color(effects.get("dry_foliage_color"));

        NbtMap attributes = data.getCompound("attributes");
        builder.skyColor = color(attribute(attributes, "visual/sky_color"));
        builder.fogColor = color(attribute(attributes, "visual/fog_color"));
        builder.waterFogColor = color(attribute(attributes, "visual/water_fog_color"));
        if (attribute(attributes, "visual/water_fog_end_distance") instanceof Number distance
                && Float.isFinite(distance.floatValue()) && distance.floatValue() >= 0.0F) {
            builder.waterFogEndDistance = distance.floatValue();
        }
        builder.precipitation = precipitation(attribute(attributes, "visual/ambient_particles"));

        return builder.isEmpty() ? null : builder.build();
    }

    /**
     * Bedrock shows at most one precipitation type, so the first Java particle it has is used.
     * Vanilla biomes append their particles to the dimension's empty list.
     */
    private static @Nullable CustomBiomePrecipitation precipitation(@Nullable Object value) {
        if (value instanceof NbtMap modifier) {
            String type = modifier.getString("modifier");
            value = "append".equals(type) || "override".equals(type) ? modifier.get("argument") : null;
        }
        if (!(value instanceof List<?> particles)) {
            return null;
        }
        for (Object element : particles) {
            if (element instanceof NbtMap particle
                    && AMBIENT_PARTICLES.get(particle.getCompound("particle").getString("type")) instanceof ParticleMapping mapping
                    && particle.get("probability") instanceof Number probability
                    && Float.isFinite(probability.floatValue()) && probability.floatValue() >= 0.0F) {
                return new GeyserCustomBiomePrecipitation(mapping.type(), probability.floatValue() * mapping.scale());
            }
        }
        return null;
    }

    /**
     * The key an environment attribute is stored under, or null when it isn't set. Like Java,
     * a name without a namespace is read as a minecraft one; the full name wins when both
     * are present.
     */
    public static @Nullable String attributeKey(Predicate<String> contains, String path) {
        String key = Identifier.DEFAULT_NAMESPACE + ":" + path;
        if (contains.test(key)) {
            return key;
        }
        return contains.test(path) ? path : null;
    }

    private static @Nullable Object attribute(NbtMap attributes, String path) {
        String key = attributeKey(attributes::containsKey, path);
        return key == null ? null : attributes.get(key);
    }

    // Java sends colors as #rrggbb strings
    private static @Nullable Color color(@Nullable Object value) {
        if (value instanceof String string && string.length() == 7 && string.startsWith("#")) {
            try {
                return new Color(Integer.parseInt(string.substring(1), 16));
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    @Override
    public @Nullable Color skyColor() {
        return skyColor;
    }

    @Override
    public @Nullable Color fogColor() {
        return fogColor;
    }

    @Override
    public @Nullable Color waterSurfaceColor() {
        return waterSurfaceColor;
    }

    @Override
    public @Nullable Float waterSurfaceOpacity() {
        return waterSurfaceOpacity;
    }

    @Override
    public @Nullable Color waterFogColor() {
        return waterFogColor;
    }

    @Override
    public @Nullable Float waterFogEndDistance() {
        return waterFogEndDistance;
    }

    @Override
    public @Nullable Color grassColor() {
        return grassColor;
    }

    @Override
    public @Nullable Color foliageColor() {
        return foliageColor;
    }

    @Override
    public @Nullable Color dryFoliageColor() {
        return dryFoliageColor;
    }

    @Override
    public @Nullable CustomBiomePrecipitation precipitation() {
        return precipitation;
    }

    private record ParticleMapping(CustomBiomePrecipitation.Type type, float scale) {
    }

    public static class Builder implements CustomBiomeAppearance.Builder {
        private @Nullable Color skyColor;
        private @Nullable Color fogColor;
        private @Nullable Color waterSurfaceColor;
        private @Nullable Float waterSurfaceOpacity;
        private @Nullable Color waterFogColor;
        private @Nullable Float waterFogEndDistance;
        private @Nullable Color grassColor;
        private @Nullable Color foliageColor;
        private @Nullable Color dryFoliageColor;
        private @Nullable CustomBiomePrecipitation precipitation;

        private boolean isEmpty() {
            return skyColor == null && fogColor == null && waterSurfaceColor == null
                && waterSurfaceOpacity == null && waterFogColor == null
                && waterFogEndDistance == null && grassColor == null
                && foliageColor == null && dryFoliageColor == null
                && precipitation == null;
        }

        @Override
        public Builder skyColor(Color skyColor) {
            this.skyColor = Objects.requireNonNull(skyColor, "skyColor may not be null");
            return this;
        }

        @Override
        public Builder fogColor(Color fogColor) {
            this.fogColor = Objects.requireNonNull(fogColor, "fogColor may not be null");
            return this;
        }

        @Override
        public Builder waterSurfaceColor(Color waterSurfaceColor) {
            this.waterSurfaceColor = Objects.requireNonNull(waterSurfaceColor, "waterSurfaceColor may not be null");
            return this;
        }

        @Override
        public Builder waterSurfaceOpacity(float waterSurfaceOpacity) {
            if (!Float.isFinite(waterSurfaceOpacity) || waterSurfaceOpacity < 0.0F || waterSurfaceOpacity > 1.0F) {
                throw new IllegalArgumentException(
                    "Water surface opacity must be between 0.0 and 1.0, got " + waterSurfaceOpacity);
            }
            this.waterSurfaceOpacity = waterSurfaceOpacity;
            return this;
        }

        @Override
        public Builder waterFogColor(Color waterFogColor) {
            this.waterFogColor = Objects.requireNonNull(waterFogColor, "waterFogColor may not be null");
            return this;
        }

        @Override
        public Builder waterFogEndDistance(float waterFogEndDistance) {
            if (!Float.isFinite(waterFogEndDistance) || waterFogEndDistance < 0.0F) {
                throw new IllegalArgumentException(
                    "Water fog end distance must be finite and non-negative, got " + waterFogEndDistance);
            }
            this.waterFogEndDistance = waterFogEndDistance;
            return this;
        }

        @Override
        public Builder grassColor(Color grassColor) {
            this.grassColor = Objects.requireNonNull(grassColor, "grassColor may not be null");
            return this;
        }

        @Override
        public Builder foliageColor(Color foliageColor) {
            this.foliageColor = Objects.requireNonNull(foliageColor, "foliageColor may not be null");
            return this;
        }

        @Override
        public Builder dryFoliageColor(Color dryFoliageColor) {
            this.dryFoliageColor = Objects.requireNonNull(dryFoliageColor, "dryFoliageColor may not be null");
            return this;
        }

        @Override
        public Builder precipitation(CustomBiomePrecipitation precipitation) {
            Objects.requireNonNull(precipitation, "precipitation may not be null");
            if (!(precipitation instanceof GeyserCustomBiomePrecipitation)) {
                throw new IllegalArgumentException("The precipitation was not created with CustomBiomePrecipitation.of()");
            }
            this.precipitation = precipitation;
            return this;
        }

        @Override
        public CustomBiomeAppearance build() {
            if (isEmpty()) {
                throw new IllegalArgumentException("A biome appearance must set at least one value");
            }
            return new GeyserCustomBiomeAppearance(this);
        }
    }
}
