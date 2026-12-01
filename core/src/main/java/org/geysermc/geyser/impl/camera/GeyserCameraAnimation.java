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

package org.geysermc.geyser.impl.camera;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraEase;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraSplineInstruction;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraPresets;
import org.geysermc.geyser.api.bedrock.camera.CameraProgressKeyFrame;
import org.geysermc.geyser.api.bedrock.camera.CameraRotationKeyFrame;
import org.geysermc.geyser.api.bedrock.camera.CameraSplineType;
import org.geysermc.geyser.api.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record GeyserCameraAnimation(
    Identifier preset,
    CameraSplineType type,
    float durationSeconds,
    List<Vector3f> points,
    List<CameraProgressKeyFrame> progressKeyFrames,
    List<CameraRotationKeyFrame> rotationKeyFrames
) implements CameraAnimation {

    /**
     * Builds the spline instruction. Rotations are sent as (-pitch, 180 - yaw, roll).
     */
    CameraSplineInstruction toBedrock() {
        List<CameraSplineInstruction.SplineProgressOption> progress = new ArrayList<>(progressKeyFrames.size());
        for (CameraProgressKeyFrame frame : progressKeyFrames) {
            progress.add(new CameraSplineInstruction.SplineProgressOption(frame.progress(), frame.timeSeconds(), ease(frame.easeType())));
        }
        List<CameraSplineInstruction.SplineRotationOption> rotation = new ArrayList<>(rotationKeyFrames.size());
        for (CameraRotationKeyFrame frame : rotationKeyFrames) {
            rotation.add(new CameraSplineInstruction.SplineRotationOption(Vector3f.from(-frame.pitch(), 180 - frame.yaw(), frame.roll()),
                frame.timeSeconds(), ease(frame.easeType())));
        }
        var splineType = switch (type) {
            case CATMULL_ROM -> org.cloudburstmc.protocol.bedrock.data.camera.CameraSplineType.CATMULL_ROM;
            case LINEAR -> org.cloudburstmc.protocol.bedrock.data.camera.CameraSplineType.LINEAR;
        };
        return new CameraSplineInstruction(durationSeconds, splineType, new ArrayList<>(points), progress, rotation, "", false);
    }

    /**
     * Where the camera is when the animation ends: the end of the path the last progress key frame is nearer to.
     */
    Vector3f restingPoint() {
        float progress = progressKeyFrames.get(progressKeyFrames.size() - 1).progress();
        return progress < 0.5f ? points.get(0) : points.get(points.size() - 1);
    }

    CameraRotationKeyFrame lastRotation() {
        return rotationKeyFrames.get(rotationKeyFrames.size() - 1);
    }

    private static CameraEase ease(CameraEaseType type) {
        return CameraEase.fromName(type.id());
    }

    public static class Builder implements CameraAnimation.Builder {
        private final CameraSplineType type;
        private final float durationSeconds;
        private Identifier preset = CameraPresets.FREE;
        private final List<Vector3f> points = new ArrayList<>();
        private final List<CameraProgressKeyFrame> progress = new ArrayList<>();
        private final List<CameraRotationKeyFrame> rotation = new ArrayList<>();

        public Builder(CameraSplineType type, float durationSeconds) {
            this.type = Objects.requireNonNull(type, "type cannot be null!");
            if (!Float.isFinite(durationSeconds) || durationSeconds <= 0) {
                throw new IllegalArgumentException("duration must be above zero, got " + durationSeconds);
            }
            this.durationSeconds = durationSeconds;
        }

        @Override
        public Builder preset(Identifier preset) {
            this.preset = Objects.requireNonNull(preset, "preset cannot be null!");
            return this;
        }

        @Override
        public Builder point(Vector3f point) {
            points.add(CameraValidation.finite(Objects.requireNonNull(point, "point cannot be null!"), "point"));
            return this;
        }

        @Override
        public Builder progress(float progress, float timeSeconds) {
            return progress(progress, timeSeconds, CameraEaseType.LINEAR);
        }

        @Override
        public Builder progress(float progress, float timeSeconds, CameraEaseType easeType) {
            return progress(new GeyserCameraProgressKeyFrame.Builder().progress(progress).timeSeconds(timeSeconds).easeType(easeType).build());
        }

        @Override
        public Builder progress(CameraProgressKeyFrame keyFrame) {
            Objects.requireNonNull(keyFrame, "keyFrame cannot be null!");
            if (!(keyFrame instanceof GeyserCameraProgressKeyFrame)) {
                throw new IllegalArgumentException("Progress key frames must be created with CameraProgressKeyFrame.builder()");
            }
            checkTime(keyFrame.timeSeconds(), this.progress.isEmpty() ? -1 : this.progress.get(this.progress.size() - 1).timeSeconds(), "progress");
            this.progress.add(keyFrame);
            return this;
        }

        @Override
        public Builder rotation(float pitch, float yaw, float roll, float timeSeconds) {
            return rotation(pitch, yaw, roll, timeSeconds, CameraEaseType.LINEAR);
        }

        @Override
        public Builder rotation(float pitch, float yaw, float roll, float timeSeconds, CameraEaseType easeType) {
            return rotation(new GeyserCameraRotationKeyFrame.Builder().rotation(pitch, yaw).roll(roll).timeSeconds(timeSeconds).easeType(easeType).build());
        }

        @Override
        public Builder rotation(CameraRotationKeyFrame keyFrame) {
            Objects.requireNonNull(keyFrame, "keyFrame cannot be null!");
            if (!(keyFrame instanceof GeyserCameraRotationKeyFrame)) {
                throw new IllegalArgumentException("Rotation key frames must be created with CameraRotationKeyFrame.builder()");
            }
            checkTime(keyFrame.timeSeconds(), this.rotation.isEmpty() ? -1 : this.rotation.get(this.rotation.size() - 1).timeSeconds(), "rotation");
            this.rotation.add(keyFrame);
            return this;
        }

        private void checkTime(float timeSeconds, float previous, String kind) {
            // The client cuts the animation at the duration however far the key frames go, and the camera jumps to the
            // end pose (1.26.60)
            CameraValidation.range(timeSeconds, 0, durationSeconds, kind + " key frame time");
            // The client does not sort key frames (1.26.60); two at the same time are a cut
            if (timeSeconds < previous) {
                throw new IllegalArgumentException(kind + " key frames must be added in time order, got " + timeSeconds + " after " + previous);
            }
        }

        @Override
        public CameraAnimation build() {
            // With fewer points the client ignores the whole instruction and the camera stays where it was (1.26.60)
            int minPoints = type == CameraSplineType.CATMULL_ROM ? 4 : 3;
            if (points.size() < minPoints) {
                throw new IllegalArgumentException("A " + type + " animation needs at least " + minPoints + " points, got " + points.size());
            }
            if (rotation.isEmpty()) {
                // The client crashes on a spline without rotation key frames (1.26.60)
                throw new IllegalArgumentException("An animation needs at least one rotation key frame");
            }

            // The client extrapolates before the first key frame and holds after the last (1.26.60), so copies at 0 and
            // at the duration make both ends hold
            List<CameraProgressKeyFrame> progress = new ArrayList<>(this.progress);
            if (progress.isEmpty()) {
                // The client crashes on a spline without progress key frames (1.26.60)
                progress.add(new GeyserCameraProgressKeyFrame(0, 0, CameraEaseType.LINEAR));
                progress.add(new GeyserCameraProgressKeyFrame(1, durationSeconds, CameraEaseType.LINEAR));
            } else {
                CameraProgressKeyFrame first = progress.get(0);
                if (first.timeSeconds() > 0) {
                    progress.add(0, new GeyserCameraProgressKeyFrame(first.progress(), 0, first.easeType()));
                }
                CameraProgressKeyFrame last = progress.get(progress.size() - 1);
                if (last.timeSeconds() < durationSeconds) {
                    progress.add(new GeyserCameraProgressKeyFrame(last.progress(), durationSeconds, last.easeType()));
                }
            }

            List<CameraRotationKeyFrame> rotation = new ArrayList<>(this.rotation);
            CameraRotationKeyFrame first = rotation.get(0);
            if (first.timeSeconds() > 0) {
                rotation.add(0, new GeyserCameraRotationKeyFrame(first.pitch(), first.yaw(), first.roll(), 0, first.easeType()));
            }
            CameraRotationKeyFrame last = rotation.get(rotation.size() - 1);
            if (last.timeSeconds() < durationSeconds) {
                rotation.add(new GeyserCameraRotationKeyFrame(last.pitch(), last.yaw(), last.roll(), durationSeconds, last.easeType()));
            }

            return new GeyserCameraAnimation(preset, type, durationSeconds, List.copyOf(points), List.copyOf(progress), List.copyOf(rotation));
        }
    }
}
