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
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A camera to switch to: a preset plus anything that should change with it. Everything in one set is sent to the
 * client together. Send it with {@link CameraData#setCamera(CameraSet)}.
 * <p>
 * Offsets left unset come from the preset. So do the position and rotation of a free camera when the preset defines
 * them; when neither the set nor the preset has one, the camera stays where it last was. The
 * {@link #lookAt() look at target}, {@link #attachedTo() attached entity} and {@link #fov() FOV} are kept from before
 * when they are not set here, as long as the new preset supports them.
 * <p>
 * A set without entities can be sent to any number of connections. A set holding a {@link GeyserEntity} only works
 * on the connection that entity belongs to.
 *
 * @since 2.13.0
 */
@ApiStatus.NonExtendable
public interface CameraSet {

    /**
     * Gets the preset to switch to.
     *
     * @return the preset
     * @since 2.13.0
     */
    Identifier preset();

    /**
     * Gets the camera position. Only presets inheriting from {@link CameraPresets#FREE} use it.
     *
     * @return the position, or null to use the preset's or keep the current one
     * @since 2.13.0
     */
    @Nullable Vector3f position();

    /**
     * Gets the camera rotation as Java pitch (x) and yaw (y). Not used when {@link #facing()} is set.
     *
     * @return the rotation, or null to use the preset's or keep the current one
     * @since 2.13.0
     */
    @Nullable Vector2f rotation();

    /**
     * Gets a position the camera turns to face.
     *
     * @return the position to face, or null if the camera uses {@link #rotation()}
     * @since 2.13.0
     */
    @Nullable Vector3f facing();

    /**
     * Gets how far the camera is moved sideways (x) and up (y) from its normal spot. Only presets
     * inheriting from {@link CameraPresets#FOLLOW_ORBIT} or {@link CameraPresets#FIXED_BOOM} use it.
     *
     * @return the view offset, or null to use the preset's
     * @see CameraPreset#viewOffset()
     * @since 2.13.0
     */
    @Nullable Vector2f viewOffset();

    /**
     * Gets the point the camera pivots around, relative to the center of the player or attached entity. Only presets
     * inheriting from {@link CameraPresets#FOLLOW_ORBIT} or {@link CameraPresets#FIXED_BOOM} use it.
     *
     * @return the entity offset, or null to use the preset's
     * @see CameraPreset#entityOffset()
     * @since 2.13.0
     */
    @Nullable Vector3f entityOffset();

    /**
     * Gets how the camera eases from the previous camera to this one.
     *
     * @return the ease type, or null to switch at once
     * @since 2.13.0
     */
    @Nullable CameraEaseType easeType();

    /**
     * Gets how long the ease takes.
     *
     * @return the ease duration in seconds
     * @since 2.13.0
     */
    @NonNegative float easeSeconds();

    /**
     * Gets a fade that runs together with the switch.
     *
     * @return the fade, or null for none
     * @since 2.13.0
     */
    @Nullable CameraFade fade();

    /**
     * Gets the entity the camera keeps looking at. Only presets inheriting from
     * {@link CameraPresets#FREE} use it.
     *
     * @return the entity, or null to keep the current one
     * @see CameraData#lookAt(GeyserEntity)
     * @since 2.13.0
     */
    @Nullable GeyserEntity lookAt();

    /**
     * Gets the offset from the center of the {@link #lookAt()} entity that the camera looks at.
     *
     * @return the offset, or null to look at the center
     * @since 2.13.0
     */
    @Nullable Vector3f lookAtOffset();

    /**
     * Gets the entity the camera follows instead of the player. Only presets inheriting from
     * {@link CameraPresets#FOLLOW_ORBIT} or {@link CameraPresets#FIXED_BOOM} use it.
     *
     * @return the entity, or null to keep the current one
     * @see CameraData#attachTo(GeyserEntity)
     * @since 2.13.0
     */
    @Nullable GeyserEntity attachedTo();

    /**
     * Gets the field of view to switch to.
     *
     * @return the field of view, or null to keep the current one
     * @see CameraData#setFov(Float)
     * @since 2.13.0
     */
    @Nullable @IntRange(from = 30, to = 110) Float fov();

    /**
     * Gets how the field of view eases to {@link #fov()}.
     *
     * @return the ease type, or null to change it at once
     * @since 2.13.0
     */
    @Nullable CameraEaseType fovEaseType();

    /**
     * Gets how long the field of view ease takes.
     *
     * @return the ease duration in seconds
     * @since 2.13.0
     */
    @NonNegative float fovEaseSeconds();

    /**
     * Creates a builder for a camera set.
     *
     * @param preset the preset to switch to, one of the {@link CameraPresets} or a preset registered for the connection
     * @return a new builder
     * @since 2.13.0
     */
    static Builder builder(Identifier preset) {
        return GeyserApi.api().provider(Builder.class, preset);
    }

    /**
     * The builder for a {@link CameraSet}.
     *
     * @since 2.13.0
     */
    interface Builder extends GenericBuilder<CameraSet> {

        /**
         * Sets the camera position.
         *
         * @param position the position
         * @return this builder
         * @throws IllegalArgumentException if a coordinate is not finite
         * @see CameraSet#position()
         * @since 2.13.0
         */
        @This
        Builder position(Vector3f position);

        /**
         * Sets the camera rotation and clears {@link #facing(Vector3f)}.
         *
         * @param pitch the Java pitch, from -90 to 90
         * @param yaw the Java yaw
         * @return this builder
         * @throws IllegalArgumentException if the pitch is out of range, or a value is not finite
         * @see CameraSet#rotation()
         * @since 2.13.0
         */
        @This
        Builder rotation(@IntRange(from = -90, to = 90) float pitch, float yaw);

        /**
         * Sets a position for the camera to face and clears {@link #rotation(float, float)}.
         *
         * @param position the position to face
         * @return this builder
         * @throws IllegalArgumentException if a coordinate is not finite
         * @see CameraSet#facing()
         * @since 2.13.0
         */
        @This
        Builder facing(Vector3f position);

        /**
         * Sets how far the camera is moved sideways and up.
         *
         * @param offset the view offset
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @see CameraSet#viewOffset()
         * @since 2.13.0
         */
        @This
        Builder viewOffset(Vector2f offset);

        /**
         * Sets the point the camera pivots around.
         *
         * @param offset the entity offset
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @see CameraSet#entityOffset()
         * @since 2.13.0
         */
        @This
        Builder entityOffset(Vector3f offset);

        /**
         * Sets how the camera eases from the previous camera to this one.
         *
         * @param type how the camera eases
         * @param seconds how long the ease takes, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the duration is negative or not finite
         * @see CameraSet#easeType()
         * @since 2.13.0
         */
        @This
        Builder ease(CameraEaseType type, @NonNegative float seconds);

        /**
         * Sets a fade that runs together with the switch.
         *
         * @param fade the fade
         * @return this builder
         * @see CameraSet#fade()
         * @since 2.13.0
         */
        @This
        Builder fade(CameraFade fade);

        /**
         * Sets the entity the camera keeps looking at, aiming at its center. The set then only works on the connection
         * the entity belongs to; {@link CameraData#setCamera(CameraSet)} throws an {@link IllegalArgumentException}
         * on any other.
         *
         * @param entity the entity to look at
         * @return this builder
         * @see CameraSet#lookAt()
         * @since 2.13.0
         */
        @This
        Builder lookAt(GeyserEntity entity);

        /**
         * Sets the entity the camera keeps looking at, aiming at a point offset from its center. The set then only works
         * on the connection the entity belongs to; {@link CameraData#setCamera(CameraSet)} throws an
         * {@link IllegalArgumentException} on any other.
         *
         * @param entity the entity to look at
         * @param offset the offset from the center of the entity
         * @return this builder
         * @throws IllegalArgumentException if a value of the offset is not finite
         * @see CameraSet#lookAt()
         * @see CameraSet#lookAtOffset()
         * @since 2.13.0
         */
        @This
        Builder lookAt(GeyserEntity entity, Vector3f offset);

        /**
         * Sets the entity the camera follows instead of the player. The set then only works on the connection the
         * entity belongs to; {@link CameraData#setCamera(CameraSet)} throws an {@link IllegalArgumentException} on
         * any other.
         *
         * @param entity the entity to follow
         * @return this builder
         * @see CameraSet#attachedTo()
         * @since 2.13.0
         */
        @This
        Builder attachTo(GeyserEntity entity);

        /**
         * Sets the field of view to switch to at once.
         *
         * @param fov the field of view, from 30 to 110
         * @return this builder
         * @throws IllegalArgumentException if the field of view is out of range
         * @see CameraSet#fov()
         * @since 2.13.0
         */
        @This
        Builder fov(@IntRange(from = 30, to = 110) float fov);

        /**
         * Sets the field of view to ease to.
         *
         * @param fov the field of view, from 30 to 110
         * @param type how the field of view eases
         * @param seconds how long the ease takes, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the field of view is out of range, or the duration is negative or not finite
         * @see CameraSet#fov()
         * @since 2.13.0
         */
        @This
        Builder fov(@IntRange(from = 30, to = 110) float fov, CameraEaseType type, @NonNegative float seconds);

        /**
         * Builds the camera set.
         *
         * @return the new camera set
         * @since 2.13.0
         */
        @Override
        CameraSet build();
    }
}
