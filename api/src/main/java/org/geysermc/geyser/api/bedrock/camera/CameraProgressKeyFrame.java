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
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.jetbrains.annotations.ApiStatus;

/**
 * How far along the path the camera of a {@link CameraAnimation} is at a point in time.
 * Added with {@link CameraAnimation.Builder#progress(CameraProgressKeyFrame)}.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface CameraProgressKeyFrame {

    /**
     * Gets how far along the path the camera is.
     *
     * @return the progress, from 0 at the first point to 1 at the last
     * @since 2.13.0
     */
    @IntRange(from = 0, to = 1) float progress();

    /**
     * Gets when the camera is there.
     *
     * @return the time since the animation started, in seconds
     * @since 2.13.0
     */
    @NonNegative float timeSeconds();

    /**
     * Gets how this key frame is eased.
     *
     * @return the ease type
     * @since 2.13.0
     */
    CameraEaseType easeType();

    /**
     * Creates a builder for a progress key frame.
     *
     * @return a new builder
     * @since 2.13.0
     */
    static Builder builder() {
        return GeyserApi.api().provider(Builder.class);
    }

    /**
     * The builder for a {@link CameraProgressKeyFrame}.
     *
     * @since 2.13.0
     */
    interface Builder extends GenericBuilder<CameraProgressKeyFrame> {

        /**
         * Sets how far along the path the camera is. Defaults to 0.
         *
         * @param progress the progress, from 0 at the first point to 1 at the last
         * @return this builder
         * @throws IllegalArgumentException if the progress is out of range
         * @see CameraProgressKeyFrame#progress()
         * @since 2.13.0
         */
        @This
        Builder progress(@IntRange(from = 0, to = 1) float progress);

        /**
         * Sets when the camera is there. Defaults to 0. The animation the key frame is added to checks the time
         * against its duration.
         *
         * @param timeSeconds the time since the animation started, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the time is negative or not finite
         * @see CameraProgressKeyFrame#timeSeconds()
         * @since 2.13.0
         */
        @This
        Builder timeSeconds(@NonNegative float timeSeconds);

        /**
         * Sets how this key frame is eased. Defaults to {@link CameraEaseType#LINEAR}.
         *
         * @param easeType the ease type
         * @return this builder
         * @see CameraProgressKeyFrame#easeType()
         * @since 2.13.0
         */
        @This
        Builder easeType(CameraEaseType easeType);

        /**
         * Builds the key frame.
         *
         * @return the new progress key frame
         * @since 2.13.0
         */
        @Override
        CameraProgressKeyFrame build();
    }
}
