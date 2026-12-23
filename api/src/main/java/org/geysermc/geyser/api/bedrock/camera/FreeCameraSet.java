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

import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.checkerframework.common.value.qual.IntRange;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A set of a {@link FreePreset}. Create one with {@link CameraSet#free(FreePreset)}.
 * <p>
 * The position and rotation come from the set, then from the preset; when neither has one, the camera stays where it
 * last was.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface FreeCameraSet extends CameraSet {

    /**
     * {@inheritDoc}
     *
     * @since 2.13.0
     */
    @Override
    FreePreset preset();

    /**
     * Gets the camera position.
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
     * Gets the entity the camera keeps looking at.
     *
     * @return the entity, or null to look at none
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
     * The builder for a {@link FreeCameraSet}.
     *
     * @since 2.13.0
     */
    interface Builder extends CameraSet.Builder<FreeCameraSet, Builder> {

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
         * Sets the camera rotation and clears {@link #facing(Vector3f)}.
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
         * Sets a position for the camera to face and clears {@link #rotation(float, float)}.
         *
         * @param position the position to face
         * @return this builder
         * @throws IllegalArgumentException if a coordinate is not finite
         * @since 2.13.0
         */
        @This
        Builder facing(Vector3f position);

        /**
         * Sets the entity the camera keeps looking at, aiming at its center. The set then only works on the connection
         * the entity belongs to; {@link CameraData#setCamera(CameraSet)} throws an {@link IllegalArgumentException}
         * on any other. When the entity is removed, the camera stays where it is and keeps its last direction.
         * <p>
         * The client does not move a camera that looks at an entity for an eased set (1.26.70), so {@link #build()}
         * throws an {@link IllegalArgumentException} if the set also has an {@link #ease(CameraEaseType, float) ease}.
         *
         * @param entity the entity to look at
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder lookAt(GeyserEntity entity);

        /**
         * Sets the entity the camera keeps looking at, aiming at a point offset from its center. The set then only works
         * on the connection the entity belongs to; {@link CameraData#setCamera(CameraSet)} throws an
         * {@link IllegalArgumentException} on any other. As with {@link #lookAt(GeyserEntity)}, the set cannot also
         * have an ease.
         *
         * @param entity the entity to look at
         * @param offset the offset from the center of the entity
         * @return this builder
         * @throws IllegalArgumentException if a value of the offset is not finite
         * @since 2.13.0
         */
        @This
        Builder lookAt(GeyserEntity entity, Vector3f offset);
    }
}
