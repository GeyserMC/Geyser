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

import org.cloudburstmc.math.vector.Vector2f;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraRotationKeyFrame;

import java.util.Objects;

public record GeyserCameraRotationKeyFrame(float pitch, float yaw, float roll, float timeSeconds, CameraEaseType easeType) implements CameraRotationKeyFrame {

    public static class Builder implements CameraRotationKeyFrame.Builder {
        private float pitch;
        private float yaw;
        private float roll;
        private float timeSeconds;
        private CameraEaseType easeType = CameraEaseType.LINEAR;

        @Override
        public Builder rotation(float pitch, float yaw) {
            CameraValidation.finite(Vector2f.from(pitch, yaw), "rotation");
            this.pitch = pitch;
            this.yaw = yaw;
            return this;
        }

        @Override
        public Builder roll(float roll) {
            if (!Float.isFinite(roll)) {
                throw new IllegalArgumentException("roll must be finite, got " + roll);
            }
            this.roll = roll;
            return this;
        }

        @Override
        public Builder timeSeconds(float timeSeconds) {
            this.timeSeconds = CameraValidation.nonNegative(timeSeconds, "timeSeconds");
            return this;
        }

        @Override
        public Builder easeType(CameraEaseType easeType) {
            this.easeType = Objects.requireNonNull(easeType, "easeType cannot be null!");
            return this;
        }

        @Override
        public CameraRotationKeyFrame build() {
            return new GeyserCameraRotationKeyFrame(pitch, yaw, roll, timeSeconds, easeType);
        }
    }
}
