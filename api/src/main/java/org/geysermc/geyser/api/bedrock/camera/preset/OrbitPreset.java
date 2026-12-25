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

package org.geysermc.geyser.api.bedrock.camera.preset;

import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.checkerframework.common.value.qual.IntRange;
import org.cloudburstmc.math.vector.Vector2f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A preset inheriting from {@link CameraPresets#FOLLOW_ORBIT}: a camera that orbits the player or attached entity at a
 * set {@link #radius() radius}. The player can turn the camera around.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface OrbitPreset extends FollowPreset {

    /**
     * {@inheritDoc}
     *
     * @since 2.13.0
     */
    @Override
    @Nullable OrbitPreset parent();

    /**
     * Gets the distance between the camera and the player or attached entity.
     *
     * @return the radius, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable @NonNegative Float radius();

    /**
     * Gets the rotation the player is turned to when this preset is first activated, as Java pitch (x) and yaw (y).
     * It is never inherited from the parent. Only clients on 1.26.50 or newer support this; older clients ignore it.
     *
     * @return the starting rotation, or null to leave the player's rotation alone
     * @since 2.13.0
     */
    @Nullable Vector2f startingRotation();

    /**
     * Creates a builder for an orbit preset, inheriting from {@link CameraPresets#FOLLOW_ORBIT} unless another parent
     * is set.
     *
     * @param identifier the identifier of the preset
     * @return a new builder
     * @throws IllegalArgumentException if the identifier uses the minecraft namespace, which is kept for built-in presets
     * @since 2.13.0
     */
    static Builder builder(Identifier identifier) {
        return GeyserApi.api().provider(Builder.class, identifier);
    }

    /**
     * The builder for an {@link OrbitPreset}.
     *
     * @since 2.13.0
     */
    interface Builder extends FollowPreset.Builder<OrbitPreset, Builder> {

        /**
         * Sets the preset to inherit from. Defaults to {@link CameraPresets#FOLLOW_ORBIT}.
         *
         * @param parent a built-in or registered orbit preset
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder parent(OrbitPreset parent);

        /**
         * Sets the distance between the camera and the player or attached entity.
         *
         * @param radius the radius, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the radius is negative or not finite
         * @since 2.13.0
         */
        @This
        Builder radius(@NonNegative float radius);

        /**
         * Sets the rotation the player is turned to when this preset is first activated.
         *
         * @param pitch the Java pitch, from -90 to 90
         * @param yaw the Java yaw
         * @return this builder
         * @throws IllegalArgumentException if the pitch is out of range, or a value is not finite
         * @since 2.13.0
         */
        @This
        Builder startingRotation(@IntRange(from = -90, to = 90) float pitch, float yaw);
    }
}
