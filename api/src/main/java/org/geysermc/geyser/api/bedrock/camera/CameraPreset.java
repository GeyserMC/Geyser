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

package org.geysermc.geyser.api.bedrock.camera;

import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.checkerframework.common.value.qual.IntRange;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.event.bedrock.SessionDefineCameraPresetsEvent;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A custom camera preset. Presets are registered per connection in the {@link SessionDefineCameraPresetsEvent}
 * and activated with {@link CameraData#setCamera(Identifier)}.
 * <p>
 * Every preset inherits from a {@link #parent()}, either one of the built-in {@link CameraPresets} or another custom preset.
 * Values left unset come from the parent, except the {@link #startingRotation() starting rotation}. Which values
 * matter depends on the built-in preset at the root of the chain, for example {@link #radius()} only does something
 * for {@link CameraPresets#FOLLOW_ORBIT}.
 *
 * @since 2.13.0
 */
@ApiStatus.NonExtendable
public interface CameraPreset {

    /**
     * Gets the identifier of this preset.
     *
     * @return the identifier
     * @since 2.13.0
     */
    Identifier identifier();

    /**
     * Gets the preset this one inherits from.
     *
     * @return the parent preset
     * @since 2.13.0
     */
    Identifier parent();

    /**
     * Gets the camera position. Only presets inheriting from {@link CameraPresets#FREE} use it.
     *
     * @return the position, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector3f position();

    /**
     * Gets the camera rotation as Java pitch (x) and yaw (y). Only presets inheriting from {@link CameraPresets#FREE}
     * use it.
     *
     * @return the rotation, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector2f rotation();

    /**
     * Gets how far the camera is moved sideways (x) and up (y) from its normal spot.
     *
     * @return the view offset, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector2f viewOffset();

    /**
     * Gets the point the camera pivots around, relative to the center of the player or attached entity.
     *
     * @return the entity offset, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector3f entityOffset();

    /**
     * Gets the distance between the camera and the player or attached entity. Only presets inheriting from
     * {@link CameraPresets#FOLLOW_ORBIT} use it.
     *
     * @return the radius, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable @NonNegative Float radius();

    /**
     * Gets where sounds are heard from.
     *
     * @return the audio listener, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable CameraAudioListener audioListener();

    /**
     * Gets whether player effects such as night vision or blindness are rendered.
     *
     * @return whether player effects are rendered, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Boolean renderPlayerEffects();

    /**
     * Gets how fast the camera turns towards the entity it {@link CameraData#lookAt looks at}, in degrees per second.
     * Zero keeps up with the entity at any speed.
     *
     * @return the rotation speed, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable @NonNegative Float lookAtRotationSpeed();

    /**
     * Gets whether the camera snaps to the entity it {@link CameraData#lookAt looks at} on the first frame, then follows
     * it at the {@link #lookAtRotationSpeed() rotation speed}.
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
     * Gets the control scheme used while this preset is active, unless one was set with
     * {@link CameraData#setControlScheme(CameraControlScheme)}.
     *
     * @return the control scheme, or null if it comes from the parent
     * @see CameraControlScheme
     * @since 2.13.0
     */
    @Nullable CameraControlScheme controlScheme();

    /**
     * Gets the rotation the player is turned to when this preset is first activated, as Java pitch (x) and yaw (y).
     * It is never inherited from the parent. Only clients on 1.26.50 or newer support this; older clients ignore it.
     *
     * @return the starting rotation, or null to leave the player's rotation alone
     * @since 2.13.0
     */
    @Nullable Vector2f startingRotation();

    /**
     * Creates a builder for a camera preset.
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
     * The builder for a {@link CameraPreset}. Every value is optional; unset values come from the parent, except the
     * starting rotation.
     *
     * @since 2.13.0
     */
    interface Builder extends GenericBuilder<CameraPreset> {

        /**
         * Sets the preset to inherit from. Defaults to {@link CameraPresets#FREE}.
         *
         * @param parent one of the {@link CameraPresets} or a preset registered before this one
         * @return this builder
         * @see CameraPreset#parent()
         * @since 2.13.0
         */
        @This
        Builder parent(Identifier parent);

        /**
         * Sets the camera position.
         *
         * @param position the position
         * @return this builder
         * @throws IllegalArgumentException if a coordinate is not finite
         * @see CameraPreset#position()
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
         * @see CameraPreset#rotation()
         * @since 2.13.0
         */
        @This
        Builder rotation(@IntRange(from = -90, to = 90) float pitch, float yaw);

        /**
         * Sets how far the camera is moved sideways and up.
         *
         * @param viewOffset the view offset
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @see CameraPreset#viewOffset()
         * @since 2.13.0
         */
        @This
        Builder viewOffset(Vector2f viewOffset);

        /**
         * Sets the point the camera pivots around.
         *
         * @param entityOffset the entity offset
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @see CameraPreset#entityOffset()
         * @since 2.13.0
         */
        @This
        Builder entityOffset(Vector3f entityOffset);

        /**
         * Sets the distance between the camera and the player or attached entity.
         *
         * @param radius the radius, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the radius is negative or not finite
         * @see CameraPreset#radius()
         * @since 2.13.0
         */
        @This
        Builder radius(@NonNegative float radius);

        /**
         * Sets where sounds are heard from.
         *
         * @param audioListener the audio listener
         * @return this builder
         * @see CameraPreset#audioListener()
         * @since 2.13.0
         */
        @This
        Builder audioListener(CameraAudioListener audioListener);

        /**
         * Sets whether player effects are rendered.
         *
         * @param renderPlayerEffects whether player effects are rendered
         * @return this builder
         * @see CameraPreset#renderPlayerEffects()
         * @since 2.13.0
         */
        @This
        Builder renderPlayerEffects(boolean renderPlayerEffects);

        /**
         * Sets how fast the camera turns towards the entity it looks at.
         *
         * @param speed the speed in degrees per second, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the speed is negative or not finite
         * @see CameraPreset#lookAtRotationSpeed()
         * @since 2.13.0
         */
        @This
        Builder lookAtRotationSpeed(@NonNegative float speed);

        /**
         * Sets whether the camera snaps to the entity it looks at on the first frame.
         *
         * @param snap whether the camera snaps
         * @return this builder
         * @see CameraPreset#snapToLookAtTarget()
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
         * @see CameraPreset#horizontalLookAtLimit()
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
         * @see CameraPreset#verticalLookAtLimit()
         * @since 2.13.0
         */
        @This
        Builder verticalLookAtLimit(Vector2f limit);

        /**
         * Sets whether the camera keeps trying to look at an entity that left the look at limits.
         *
         * @param continueLookingAt whether the camera keeps looking
         * @return this builder
         * @see CameraPreset#continueLookingAt()
         * @since 2.13.0
         */
        @This
        Builder continueLookingAt(boolean continueLookingAt);

        /**
         * Sets the control scheme used while this preset is active.
         *
         * @param controlScheme the control scheme
         * @return this builder
         * @see CameraPreset#controlScheme()
         * @since 2.13.0
         */
        @This
        Builder controlScheme(CameraControlScheme controlScheme);

        /**
         * Sets the rotation the player is turned to when this preset is first activated.
         *
         * @param pitch the Java pitch, from -90 to 90
         * @param yaw the Java yaw
         * @return this builder
         * @throws IllegalArgumentException if the pitch is out of range, or a value is not finite
         * @see CameraPreset#startingRotation()
         * @since 2.13.0
         */
        @This
        Builder startingRotation(@IntRange(from = -90, to = 90) float pitch, float yaw);

        /**
         * Builds the preset.
         *
         * @return the new preset
         * @since 2.13.0
         */
        @Override
        CameraPreset build();
    }
}
