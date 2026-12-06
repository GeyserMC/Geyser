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
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.jetbrains.annotations.ApiStatus;

/**
 * Where the camera of a {@link CameraAnimation} looks at a point in time.
 * Added with {@link CameraAnimation.Builder#rotation(CameraRotationKeyFrame)}.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface CameraRotationKeyFrame {

    /**
     * Gets the pitch. Going past 90 or -90 turns the camera over.
     *
     * @return the Java pitch
     * @since 2.13.0
     */
    float pitch();

    /**
     * Gets the yaw.
     *
     * @return the Java yaw
     * @since 2.13.0
     */
    float yaw();

    /**
     * Gets the roll around the view direction.
     *
     * @return the roll in degrees
     * @since 2.13.0
     */
    float roll();

    /**
     * Gets when the camera looks that way.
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
     * Creates a builder for a rotation key frame.
     *
     * @return a new builder
     * @since 2.13.0
     */
    static Builder builder() {
        return GeyserApi.api().provider(Builder.class);
    }

    /**
     * The builder for a {@link CameraRotationKeyFrame}.
     *
     * @since 2.13.0
     */
    interface Builder extends GenericBuilder<CameraRotationKeyFrame> {

        /**
         * Sets where the camera looks. Defaults to a pitch and yaw of 0.
         *
         * @param pitch the Java pitch; going past 90 or -90 turns the camera over
         * @param yaw the Java yaw
         * @return this builder
         * @throws IllegalArgumentException if a value is not finite
         * @see CameraRotationKeyFrame#pitch()
         * @see CameraRotationKeyFrame#yaw()
         * @since 2.13.0
         */
        @This
        Builder rotation(float pitch, float yaw);

        /**
         * Sets the roll around the view direction. Defaults to 0.
         *
         * @param roll the roll in degrees
         * @return this builder
         * @throws IllegalArgumentException if the roll is not finite
         * @see CameraRotationKeyFrame#roll()
         * @since 2.13.0
         */
        @This
        Builder roll(float roll);

        /**
         * Sets when the camera looks that way. Defaults to 0. The animation the key frame is added to checks the time
         * against its duration.
         *
         * @param timeSeconds the time since the animation started, zero or more
         * @return this builder
         * @throws IllegalArgumentException if the time is negative or not finite
         * @see CameraRotationKeyFrame#timeSeconds()
         * @since 2.13.0
         */
        @This
        Builder timeSeconds(@NonNegative float timeSeconds);

        /**
         * Sets how this key frame is eased. Defaults to {@link CameraEaseType#LINEAR}.
         *
         * @param easeType the ease type
         * @return this builder
         * @see CameraRotationKeyFrame#easeType()
         * @since 2.13.0
         */
        @This
        Builder easeType(CameraEaseType easeType);

        /**
         * Builds the key frame.
         *
         * @return the new rotation key frame
         * @since 2.13.0
         */
        @Override
        CameraRotationKeyFrame build();
    }
}
