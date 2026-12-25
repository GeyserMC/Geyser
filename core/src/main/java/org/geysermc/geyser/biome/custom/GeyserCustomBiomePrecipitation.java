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

import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.api.biome.custom.CustomBiomePrecipitation;
import org.geysermc.geyser.api.util.Identifier;

import java.util.Map;
import java.util.Objects;

public record GeyserCustomBiomePrecipitation(Identifier type, float density) implements CustomBiomePrecipitation {
    // The supported Bedrock types, with the Java ambient particle each one shows and its probability to density
    // scale, taken from the vanilla Nether biomes on both editions. Types are paths, since identifiers can only be
    // created once the API is loaded
    private static final Map<String, JavaParticle> TYPES = Map.of(
        "ash", new JavaParticle("minecraft:ash", 0.05F / 0.00625F),
        "white_ash", new JavaParticle("minecraft:white_ash", 2.0F / 0.118093334F),
        "red_spores", new JavaParticle("minecraft:crimson_spore", 0.25F / 0.025F),
        "blue_spores", new JavaParticle("minecraft:warped_spore", 0.25F / 0.01428F));

    public GeyserCustomBiomePrecipitation {
        Objects.requireNonNull(type, "type may not be null");
        if (!type.vanilla() || !TYPES.containsKey(type.path())) {
            throw new IllegalArgumentException("Unsupported precipitation type " + type + ", must be one of " + TYPES.keySet());
        }
        if (!Float.isFinite(density) || density < 0.0F) {
            throw new IllegalArgumentException("Precipitation density must be finite and non-negative, got " + density);
        }
    }

    /**
     * The precipitation a Java ambient particle shows as, or null when Bedrock has no equivalent.
     */
    public static @Nullable CustomBiomePrecipitation fromJavaParticle(String particle, float probability) {
        for (Map.Entry<String, JavaParticle> entry : TYPES.entrySet()) {
            if (entry.getValue().particle().equals(particle)) {
                return new GeyserCustomBiomePrecipitation(Identifier.of(Identifier.DEFAULT_NAMESPACE, entry.getKey()),
                    probability * entry.getValue().scale());
            }
        }
        return null;
    }

    private record JavaParticle(String particle, float scale) {
    }
}
