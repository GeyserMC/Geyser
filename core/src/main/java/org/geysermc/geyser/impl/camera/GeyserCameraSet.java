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

import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraFade;
import org.geysermc.geyser.api.bedrock.camera.CameraSet;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.util.Identifier;

import java.util.Objects;

public record GeyserCameraSet(
    Identifier preset,
    @Nullable Vector3f position,
    @Nullable Vector2f rotation,
    @Nullable Vector3f facing,
    @Nullable Vector2f viewOffset,
    @Nullable Vector3f entityOffset,
    @Nullable CameraEaseType easeType,
    float easeSeconds,
    @Nullable CameraFade fade,
    @Nullable GeyserEntity lookAt,
    @Nullable Vector3f lookAtOffset,
    @Nullable GeyserEntity attachedTo,
    @Nullable Float fov,
    @Nullable CameraEaseType fovEaseType,
    float fovEaseSeconds
) implements CameraSet {

    /**
     * Whether the set moves or turns the camera itself, which only presets inheriting from free can do.
     */
    boolean hasPose() {
        return position != null || rotation != null || facing != null;
    }

    public static class Builder implements CameraSet.Builder {
        private final Identifier preset;
        private Vector3f position;
        private Vector2f rotation;
        private Vector3f facing;
        private Vector2f viewOffset;
        private Vector3f entityOffset;
        private CameraEaseType easeType;
        private float easeSeconds;
        private CameraFade fade;
        private GeyserEntity lookAt;
        private Vector3f lookAtOffset;
        private GeyserEntity attachedTo;
        private Float fov;
        private CameraEaseType fovEaseType;
        private float fovEaseSeconds;

        public Builder(Identifier preset) {
            this.preset = Objects.requireNonNull(preset, "preset cannot be null!");
        }

        @Override
        public Builder position(Vector3f position) {
            this.position = CameraValidation.finite(Objects.requireNonNull(position, "position cannot be null!"), "position");
            return this;
        }

        @Override
        public Builder rotation(float pitch, float yaw) {
            this.rotation = CameraValidation.rotation(Vector2f.from(pitch, yaw), "rotation");
            this.facing = null;
            return this;
        }

        @Override
        public Builder facing(Vector3f position) {
            this.facing = CameraValidation.finite(Objects.requireNonNull(position, "facing cannot be null!"), "facing");
            this.rotation = null;
            return this;
        }

        @Override
        public Builder viewOffset(Vector2f offset) {
            this.viewOffset = CameraValidation.finite(Objects.requireNonNull(offset, "viewOffset cannot be null!"), "viewOffset");
            return this;
        }

        @Override
        public Builder entityOffset(Vector3f offset) {
            this.entityOffset = CameraValidation.finite(Objects.requireNonNull(offset, "entityOffset cannot be null!"), "entityOffset");
            return this;
        }

        @Override
        public Builder ease(CameraEaseType type, float seconds) {
            Objects.requireNonNull(type, "ease type cannot be null!");
            this.easeSeconds = CameraValidation.nonNegative(seconds, "ease seconds");
            this.easeType = type;
            return this;
        }

        @Override
        public Builder fade(CameraFade fade) {
            this.fade = Objects.requireNonNull(fade, "fade cannot be null!");
            return this;
        }

        @Override
        public Builder lookAt(GeyserEntity entity) {
            this.lookAt = Objects.requireNonNull(entity, "entity cannot be null!");
            this.lookAtOffset = null;
            return this;
        }

        @Override
        public Builder lookAt(GeyserEntity entity, Vector3f offset) {
            Objects.requireNonNull(entity, "entity cannot be null!");
            this.lookAtOffset = CameraValidation.finite(Objects.requireNonNull(offset, "offset cannot be null!"), "lookAt offset");
            this.lookAt = entity;
            return this;
        }

        @Override
        public Builder attachTo(GeyserEntity entity) {
            this.attachedTo = Objects.requireNonNull(entity, "entity cannot be null!");
            return this;
        }

        @Override
        public Builder fov(float fov) {
            this.fov = CameraValidation.fov(fov);
            this.fovEaseType = null;
            this.fovEaseSeconds = 0;
            return this;
        }

        @Override
        public Builder fov(float fov, CameraEaseType type, float seconds) {
            Objects.requireNonNull(type, "fov ease type cannot be null!");
            CameraValidation.nonNegative(seconds, "fov ease seconds");
            this.fov = CameraValidation.fov(fov);
            this.fovEaseType = type;
            this.fovEaseSeconds = seconds;
            return this;
        }

        @Override
        public CameraSet build() {
            return new GeyserCameraSet(preset, position, rotation, facing, viewOffset, entityOffset, easeType, easeSeconds, fade,
                lookAt, lookAtOffset, attachedTo, fov, fovEaseType, fovEaseSeconds);
        }
    }
}
