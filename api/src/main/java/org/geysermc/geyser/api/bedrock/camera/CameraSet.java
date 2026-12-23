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

import org.geysermc.geyser.api.bedrock.camera.preset.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FollowPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.geysermc.geyser.api.bedrock.camera.preset.PerspectivePreset;
import org.checkerframework.checker.index.qual.NonNegative;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.checkerframework.common.value.qual.IntRange;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A camera to switch to: a preset plus anything that should change with it. Everything in one set is sent to the
 * client together. Send it with {@link CameraData#setCamera(CameraSet)}.
 * <p>
 * There is one kind of set per kind of preset, so only what the preset can do can be set:
 * <ul>
 *     <li>{@link #free(FreePreset)}: position, rotation, and an entity to look at</li>
 *     <li>{@link #follow(FollowPreset)}: offsets, and an entity to follow</li>
 *     <li>{@link #perspective(PerspectivePreset)}: the player's own view</li>
 * </ul>
 * A set describes the camera completely: an entity it does not look at or follow is dropped. Only the
 * {@link #fov() field of view} is kept from before when the set leaves it out, since it belongs to the connection.
 * <p>
 * A set without entities can be sent to any number of connections. A set holding a
 * {@link org.geysermc.geyser.api.entity.type.GeyserEntity} only works on the connection that entity belongs to.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface CameraSet {

    /**
     * Gets the preset to switch to.
     *
     * @return the preset
     * @since 2.13.0
     */
    CameraPreset preset();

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
     * Creates a builder for a set of a free preset.
     *
     * @param preset the preset to switch to
     * @return a new builder
     * @since 2.13.0
     */
    static FreeCameraSet.Builder free(FreePreset preset) {
        return GeyserApi.api().provider(FreeCameraSet.Builder.class, preset);
    }

    /**
     * Creates a builder for a set of an orbit or boom preset.
     *
     * @param preset the preset to switch to
     * @return a new builder
     * @since 2.13.0
     */
    static FollowCameraSet.Builder follow(FollowPreset preset) {
        return GeyserApi.api().provider(FollowCameraSet.Builder.class, preset);
    }

    /**
     * Creates a builder for a set of a perspective preset.
     *
     * @param preset the preset to switch to
     * @return a new builder
     * @since 2.13.0
     */
    static PerspectiveCameraSet.Builder perspective(PerspectivePreset preset) {
        return GeyserApi.api().provider(PerspectiveCameraSet.Builder.class, preset);
    }

    /**
     * The values every kind of set has.
     *
     * @param <S> the kind of set built
     * @param <B> the builder itself
     * @since 2.13.0
     */
    interface Builder<S extends CameraSet, B extends Builder<S, B>> extends GenericBuilder<S> {

        /**
         * Sets how the camera eases from the previous camera to this one. The client ignores an ease into a first
         * person preset and cuts to it (1.26.70). It does not move a free camera that looks at an entity for an eased
         * set (1.26.70), so a {@link FreeCameraSet} cannot have both an ease and an entity to look at.
         *
         * @param type how the camera eases
         * @param seconds how long the ease takes, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the duration is negative or not finite
         * @since 2.13.0
         */
        @This
        B ease(CameraEaseType type, @NonNegative float seconds);

        /**
         * Sets a fade that runs together with the switch.
         *
         * @param fade the fade
         * @return this builder
         * @since 2.13.0
         */
        @This
        B fade(CameraFade fade);

        /**
         * Sets the field of view to switch to at once.
         *
         * @param fov the field of view, from 30 to 110
         * @return this builder
         * @throws IllegalArgumentException if the field of view is out of range
         * @since 2.13.0
         */
        @This
        B fov(@IntRange(from = 30, to = 110) float fov);

        /**
         * Sets the field of view to ease to.
         *
         * @param fov the field of view, from 30 to 110
         * @param type how the field of view eases
         * @param seconds how long the ease takes, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the field of view is out of range, or the duration is negative or not finite
         * @since 2.13.0
         */
        @This
        B fov(@IntRange(from = 30, to = 110) float fov, CameraEaseType type, @NonNegative float seconds);

        /**
         * Builds the camera set.
         *
         * @return the new camera set
         * @since 2.13.0
         */
        @Override
        S build();
    }
}
