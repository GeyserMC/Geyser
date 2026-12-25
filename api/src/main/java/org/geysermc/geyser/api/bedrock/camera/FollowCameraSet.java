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

import org.geysermc.geyser.api.bedrock.camera.preset.BoomPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FollowPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.OrbitPreset;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A set of an {@link OrbitPreset} or {@link BoomPreset}. Create one with {@link CameraSet#follow(FollowPreset)}.
 * Offsets left unset come from the preset.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface FollowCameraSet extends CameraSet {

    /**
     * {@inheritDoc}
     *
     * @since 2.13.0
     */
    @Override
    FollowPreset preset();

    /**
     * Gets how far the camera is moved sideways (x) and up (y) from its normal spot.
     *
     * @return the view offset, or null to use the preset's
     * @since 2.13.0
     */
    @Nullable Vector2f viewOffset();

    /**
     * Gets the point the camera pivots around, relative to the center of the player or attached entity.
     * Y is up. On an orbit camera x is to the right of that entity and z the way it faces, on a boom camera x is to the
     * camera's right and z the way the camera faces (1.26.70).
     *
     * @return the entity offset, or null to use the preset's
     * @since 2.13.0
     */
    @Nullable Vector3f entityOffset();

    /**
     * Gets the entity the camera follows instead of the player.
     *
     * @return the entity, or null to follow the player
     * @since 2.13.0
     */
    @Nullable GeyserEntity attachedTo();

    /**
     * The builder for a {@link FollowCameraSet}.
     *
     * @since 2.13.0
     */
    interface Builder extends CameraSet.Builder<FollowCameraSet, Builder> {

        /**
         * Sets how far the camera is moved sideways and up.
         *
         * @param offset the view offset
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @since 2.13.0
         */
        @This
        Builder viewOffset(Vector2f offset);

        /**
         * Sets the point the camera pivots around.
         *
         * @param offset the entity offset, with the axes of {@link FollowCameraSet#entityOffset()}
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @since 2.13.0
         */
        @This
        Builder entityOffset(Vector3f offset);

        /**
         * Sets the entity the camera follows instead of the player. The set then only works on the connection the
         * entity belongs to; {@link CameraData#setCamera(CameraSet)} throws an {@link IllegalArgumentException} on
         * any other. When the entity is removed, the camera follows the player again.
         *
         * @param entity the entity to follow
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder attachTo(GeyserEntity entity);
    }
}
