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
import org.checkerframework.checker.index.qual.Positive;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.checkerframework.common.value.qual.IntRange;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;

/**
 * A camera flight along a path of points, played by the client on its own. Unlike a {@link CameraSet}, an animation
 * can also roll the camera. Play it with {@link CameraData#playAnimation(CameraAnimation)}.
 * <p>
 * Two lists of key frames drive the animation. Progress key frames say how far along the path the camera is at a
 * given time, and rotation key frames say where it looks. The client interpolates between key frames. Without progress
 * key frames, the camera goes from the first point to the last over the whole duration. Before the first key frame
 * and after the last, the camera holds that key frame's value. The roll only lasts while the animation plays; when it
 * ends, the camera snaps back to no roll.
 * <p>
 * Positions are world coordinates, and rotations use Java's pitch and yaw. Rotations are interpolated as plain
 * numbers, so a yaw going from 350 to 10 turns the long way round; use 370 instead.
 * <p>
 * One animation can be played for any number of connections.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface CameraAnimation {

    /**
     * Gets the preset the animation plays with, which inherits from {@link CameraPresets#FREE}.
     *
     * @return the preset
     * @since 2.13.0
     */
    Identifier preset();

    /**
     * Gets how the camera moves between the points.
     *
     * @return the type of path
     * @since 2.13.0
     */
    CameraSplineType type();

    /**
     * Gets how long the animation plays.
     *
     * @return the duration in seconds
     * @since 2.13.0
     */
    @Positive float durationSeconds();

    /**
     * Gets the points of the camera path, in world coordinates.
     *
     * @return an unmodifiable list of the points
     * @since 2.13.0
     */
    List<Vector3f> points();

    /**
     * Gets the progress key frames, ordered by the time they are played. Geyser adds copies of the first and last key
     * frame where needed, so the list always starts at zero seconds and ends at the duration.
     *
     * @return an unmodifiable list of the progress key frames
     * @since 2.13.0
     */
    List<CameraProgressKeyFrame> progressKeyFrames();

    /**
     * Gets the rotation key frames, ordered by the time they are played. Geyser adds copies of the first and last key
     * frame where needed, so the list always starts at zero seconds and ends at the duration.
     *
     * @return an unmodifiable list of the rotation key frames
     * @since 2.13.0
     */
    List<CameraRotationKeyFrame> rotationKeyFrames();

    /**
     * Creates a builder for a camera animation.
     *
     * @param type how the camera moves between the points
     * @param durationSeconds how long the animation plays, in seconds
     * @return a new builder
     * @throws IllegalArgumentException if the duration is not above zero
     * @since 2.13.0
     */
    static Builder builder(CameraSplineType type, @Positive float durationSeconds) {
        return GeyserApi.api().provider(Builder.class, type, durationSeconds);
    }

    /**
     * The builder for a {@link CameraAnimation}. Key frames of each kind have to be added in time order; two at the
     * same time make a cut.
     *
     * @since 2.13.0
     */
    interface Builder extends GenericBuilder<CameraAnimation> {

        /**
         * Sets the preset to play the animation with. Defaults to {@link CameraPresets#FREE}.
         * The preset has to inherit from it, which is checked when the animation is played or registered.
         *
         * @param preset the preset
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder preset(Identifier preset);

        /**
         * Adds a point to the end of the path.
         *
         * @param point the point, in world coordinates
         * @return this builder
         * @throws IllegalArgumentException if a coordinate is not finite
         * @since 2.13.0
         */
        @This
        Builder point(Vector3f point);

        /**
         * Adds a progress key frame with linear easing.
         *
         * @param progress how far along the path, from 0 at the first point to 1 at the last
         * @param timeSeconds the time since the animation started, from 0 to the duration
         * @return this builder
         * @throws IllegalArgumentException if a value is out of range, or the time is before the previous progress key frame
         * @see CameraProgressKeyFrame
         * @since 2.13.0
         */
        @This
        Builder progress(@IntRange(from = 0, to = 1) float progress, @NonNegative float timeSeconds);

        /**
         * Adds a progress key frame.
         *
         * @param progress how far along the path, from 0 at the first point to 1 at the last
         * @param timeSeconds the time since the animation started, from 0 to the duration
         * @param easeType how this key frame is eased
         * @return this builder
         * @throws IllegalArgumentException if a value is out of range, or the time is before the previous progress key frame
         * @see CameraProgressKeyFrame
         * @since 2.13.0
         */
        @This
        Builder progress(@IntRange(from = 0, to = 1) float progress, @NonNegative float timeSeconds, CameraEaseType easeType);

        /**
         * Adds a progress key frame.
         *
         * @param keyFrame the key frame, created with {@link CameraProgressKeyFrame#builder()}
         * @return this builder
         * @throws IllegalArgumentException if the time is after the duration or before the previous progress key frame
         * @since 2.13.0
         */
        @This
        Builder progress(CameraProgressKeyFrame keyFrame);

        /**
         * Adds a rotation key frame with linear easing.
         *
         * @param pitch the Java pitch; going past 90 or -90 turns the camera over
         * @param yaw the Java yaw
         * @param roll the roll around the view direction, in degrees
         * @param timeSeconds the time since the animation started, from 0 to the duration
         * @return this builder
         * @throws IllegalArgumentException if a value is out of range, or the time is before the previous rotation key frame
         * @see CameraRotationKeyFrame
         * @since 2.13.0
         */
        @This
        Builder rotation(float pitch, float yaw, float roll, @NonNegative float timeSeconds);

        /**
         * Adds a rotation key frame.
         *
         * @param pitch the Java pitch; going past 90 or -90 turns the camera over
         * @param yaw the Java yaw
         * @param roll the roll around the view direction, in degrees
         * @param timeSeconds the time since the animation started, from 0 to the duration
         * @param easeType how this key frame is eased
         * @return this builder
         * @throws IllegalArgumentException if a value is out of range, or the time is before the previous rotation key frame
         * @see CameraRotationKeyFrame
         * @since 2.13.0
         */
        @This
        Builder rotation(float pitch, float yaw, float roll, @NonNegative float timeSeconds, CameraEaseType easeType);

        /**
         * Adds a rotation key frame.
         *
         * @param keyFrame the key frame, created with {@link CameraRotationKeyFrame#builder()}
         * @return this builder
         * @throws IllegalArgumentException if the time is after the duration or before the previous rotation key frame
         * @since 2.13.0
         */
        @This
        Builder rotation(CameraRotationKeyFrame keyFrame);

        /**
         * Builds the animation. A path needs at least 4 points for {@link CameraSplineType#CATMULL_ROM} and 3 for
         * {@link CameraSplineType#LINEAR}, since the client ignores a shorter one. It also needs at least one rotation
         * key frame, or the client crashes.
         *
         * @return the new camera animation
         * @throws IllegalArgumentException if the path has too few points or there is no rotation key frame
         * @since 2.13.0
         */
        @Override
        CameraAnimation build();
    }
}
