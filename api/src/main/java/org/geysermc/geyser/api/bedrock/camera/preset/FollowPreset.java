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

import org.geysermc.geyser.api.bedrock.camera.FollowCameraSet;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A preset that follows the player, or the entity it is {@link FollowCameraSet.Builder#attachTo(GeyserEntity) attached}
 * to: either an {@link OrbitPreset} or a {@link BoomPreset}. Only these presets can be attached to an entity or have
 * offsets.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface FollowPreset extends CameraPreset {

    /**
     * {@inheritDoc}
     *
     * @since 2.13.0
     */
    @Override
    @Nullable FollowPreset parent();

    /**
     * Gets how far the camera is moved sideways (x) and up (y) from its normal spot.
     *
     * @return the view offset, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector2f viewOffset();

    /**
     * Gets the point the camera pivots around, relative to the center of the player or attached entity.
     * Y is up. On an orbit camera x is to the right of that entity and z the way it faces, on a boom camera x is to the
     * camera's right and z the way the camera faces (1.26.70).
     *
     * @return the entity offset, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Vector3f entityOffset();

    /**
     * The values every follow preset has.
     *
     * @param <P> the kind of preset built
     * @param <B> the builder itself
     * @since 2.13.0
     */
    interface Builder<P extends FollowPreset, B extends Builder<P, B>> extends CameraPreset.Builder<P, B> {

        /**
         * Sets how far the camera is moved sideways and up.
         *
         * @param viewOffset the view offset
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @since 2.13.0
         */
        @This
        B viewOffset(Vector2f viewOffset);

        /**
         * Sets the point the camera pivots around.
         *
         * @param entityOffset the entity offset, with the axes of {@link FollowPreset#entityOffset()}
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @since 2.13.0
         */
        @This
        B entityOffset(Vector3f entityOffset);
    }
}
