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

import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.FreeCameraSet;
import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.checkerframework.common.value.qual.IntRange;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A preset inheriting from {@link CameraPresets#FREE}: a camera at a position of its own. Only these presets can be
 * given a position or rotation, {@link FreeCameraSet.Builder#lookAt(GeyserEntity) look at} an entity, and play a
 * {@link CameraAnimation}.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface FreePreset extends CameraPreset {

    /**
     * {@inheritDoc}
     *
     * @since 2.13.0
     */
    @Override
    @Nullable FreePreset parent();

    /**
     * Gets the camera position.
     *
     * @return the position, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector3f position();

    /**
     * Gets the camera rotation as Java pitch (x) and yaw (y).
     *
     * @return the rotation, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector2f rotation();

    /**
     * Gets how fast the camera turns towards the entity it looks at, in degrees per second.
     * Zero keeps up with the entity at any speed.
     *
     * @return the rotation speed, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable @NonNegative Float lookAtRotationSpeed();

    /**
     * Gets whether the camera snaps to the entity it looks at on the first frame, then follows it at the
     * {@link #lookAtRotationSpeed() rotation speed}.
     *
     * @return whether the camera snaps to the entity, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Boolean snapToLookAtTarget();

    /**
     * Gets how far the camera can turn left (x) and right (y) while looking at an entity, in degrees from the direction
     * it faced when the look at started.
     *
     * @return the horizontal limit, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector2f horizontalLookAtLimit();

    /**
     * Gets the lowest (x) and highest (y) angle the camera can turn to while looking at an entity, where 0 is straight
     * down, 90 the horizon and 180 straight up.
     *
     * @return the vertical limit, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector2f verticalLookAtLimit();

    /**
     * Gets whether the camera keeps trying to look at an entity that left the look at limits, instead of turning back
     * to where it first faced.
     *
     * @return whether the camera keeps looking, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Boolean continueLookingAt();

    /**
     * Creates a builder for a free preset, inheriting from {@link CameraPresets#FREE} unless another parent is set.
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
     * The builder for a {@link FreePreset}.
     *
     * @since 2.13.0
     */
    interface Builder extends CameraPreset.Builder<FreePreset, Builder> {

        /**
         * Sets the preset to inherit from. Defaults to {@link CameraPresets#FREE}.
         *
         * @param parent a built-in or registered free preset
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder parent(FreePreset parent);

        /**
         * Sets the camera position.
         *
         * @param position the position
         * @return this builder
         * @throws IllegalArgumentException if a coordinate is not finite
         * @since 2.13.0
         */
        @This
        Builder position(Vector3f position);

        /**
         * Sets the camera rotation.
         *
         * @param pitch the Java pitch, from -90 to 90
         * @param yaw the Java yaw
         * @return this builder
         * @throws IllegalArgumentException if the pitch is out of range, or a value is not finite
         * @since 2.13.0
         */
        @This
        Builder rotation(@IntRange(from = -90, to = 90) float pitch, float yaw);

        /**
         * Sets how fast the camera turns towards the entity it looks at.
         *
         * @param speed the speed in degrees per second, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the speed is negative or not finite
         * @since 2.13.0
         */
        @This
        Builder lookAtRotationSpeed(@NonNegative float speed);

        /**
         * Sets whether the camera snaps to the entity it looks at on the first frame.
         *
         * @param snap whether the camera snaps
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder snapToLookAtTarget(boolean snap);

        /**
         * Sets how far the camera can turn left and right while looking at an entity.
         *
         * @param limit the angles to the left (x) and right (y), both zero or more
         * @return this builder
         * @throws IllegalArgumentException if an angle is negative or not finite
         * @since 2.13.0
         */
        @This
        Builder horizontalLookAtLimit(Vector2f limit);

        /**
         * Sets the lowest and highest angle the camera can turn to while looking at an entity.
         *
         * @param limit the lowest (x) and highest (y) angle, both from 0 to 180
         * @return this builder
         * @throws IllegalArgumentException if an angle is outside 0 to 180 or the lowest is above the highest
         * @since 2.13.0
         */
        @This
        Builder verticalLookAtLimit(Vector2f limit);

        /**
         * Sets whether the camera keeps trying to look at an entity that left the look at limits.
         *
         * @param continueLookingAt whether the camera keeps looking
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder continueLookingAt(boolean continueLookingAt);
    }
}
