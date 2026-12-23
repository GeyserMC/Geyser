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
import org.geysermc.geyser.api.bedrock.camera.preset.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.CameraSet;
import org.geysermc.geyser.api.bedrock.camera.FollowCameraSet;
import org.geysermc.geyser.api.bedrock.camera.preset.FollowPreset;
import org.geysermc.geyser.api.bedrock.camera.FreeCameraSet;
import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.geysermc.geyser.api.bedrock.camera.PerspectiveCameraSet;
import org.geysermc.geyser.api.bedrock.camera.preset.PerspectivePreset;
import org.geysermc.geyser.api.entity.type.GeyserEntity;

import java.util.Objects;

/**
 * A set of one kind. Every kind answers every question here, so the camera code reads them the same way; a kind
 * answers null for what it cannot have.
 */
public sealed interface GeyserCameraSet extends CameraSet permits GeyserCameraSet.Free, GeyserCameraSet.Follow, GeyserCameraSet.Perspective {

    @Override
    GeyserCameraPreset preset();

    default @Nullable Vector3f position() {
        return null;
    }

    default @Nullable Vector2f rotation() {
        return null;
    }

    default @Nullable Vector3f facing() {
        return null;
    }

    default @Nullable Vector2f viewOffset() {
        return null;
    }

    default @Nullable Vector3f entityOffset() {
        return null;
    }

    default @Nullable GeyserEntity lookAt() {
        return null;
    }

    default @Nullable Vector3f lookAtOffset() {
        return null;
    }

    default @Nullable GeyserEntity attachedTo() {
        return null;
    }

    /**
     * This set without the entity it looks at or follows and without its fade, which happens once, to tell whether
     * two sets differ only in the entity.
     */
    GeyserCameraSet withoutBindings();

    /**
     * A set of only the preset, as {@code CameraData#setCamera(CameraPreset)} sends.
     */
    static GeyserCameraSet of(CameraPreset preset) {
        Objects.requireNonNull(preset, "preset cannot be null!");
        if (preset instanceof GeyserCameraPreset.Free free) {
            return new Free.Builder(free).build();
        }
        if (preset instanceof GeyserCameraPreset.Follow follow) {
            return new Follow.Builder(follow).build();
        }
        if (preset instanceof GeyserCameraPreset.Perspective perspective) {
            return new Perspective.Builder(perspective).build();
        }
        throw new IllegalArgumentException("Camera presets must be created with their builder or taken from CameraPresets");
    }

    private static <T extends GeyserCameraPreset> T requireGeyser(CameraPreset preset, Class<T> kind) {
        return GeyserCameraPresetBuilder.requireGeyser(preset, kind);
    }

    record Free(
        GeyserCameraPreset.Free preset,
        @Nullable Vector3f position,
        @Nullable Vector2f rotation,
        @Nullable Vector3f facing,
        @Nullable CameraEaseType easeType,
        float easeSeconds,
        @Nullable CameraFade fade,
        @Nullable GeyserEntity lookAt,
        @Nullable Vector3f lookAtOffset,
        @Nullable Float fov,
        @Nullable CameraEaseType fovEaseType,
        float fovEaseSeconds
    ) implements GeyserCameraSet, FreeCameraSet {

        @Override
        public Free withoutBindings() {
            return new Free(preset, position, rotation, facing, easeType, easeSeconds, null, null, null, fov, fovEaseType, fovEaseSeconds);
        }

        public static final class Builder extends CommonBuilder<FreeCameraSet, FreeCameraSet.Builder> implements FreeCameraSet.Builder {
            private final GeyserCameraPreset.Free preset;
            private Vector3f position;
            private Vector2f rotation;
            private Vector3f facing;
            private GeyserEntity lookAt;
            private Vector3f lookAtOffset;

            public Builder(FreePreset preset) {
                this.preset = requireGeyser(preset, GeyserCameraPreset.Free.class);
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
            public Free build() {
                if (easeType != null && lookAt != null) {
                    // The client does not move a free camera that looks at an entity for an eased set (1.26.70)
                    throw new IllegalArgumentException("A free camera set cannot both ease and look at an entity");
                }
                return new Free(preset, position, rotation, facing, easeType, easeSeconds, fade, lookAt, lookAtOffset,
                    fov, fovEaseType, fovEaseSeconds);
            }
        }
    }

    record Follow(
        GeyserCameraPreset.Follow preset,
        @Nullable Vector2f viewOffset,
        @Nullable Vector3f entityOffset,
        @Nullable CameraEaseType easeType,
        float easeSeconds,
        @Nullable CameraFade fade,
        @Nullable GeyserEntity attachedTo,
        @Nullable Float fov,
        @Nullable CameraEaseType fovEaseType,
        float fovEaseSeconds
    ) implements GeyserCameraSet, FollowCameraSet {

        @Override
        public Follow withoutBindings() {
            return new Follow(preset, viewOffset, entityOffset, easeType, easeSeconds, null, null, fov, fovEaseType, fovEaseSeconds);
        }

        public static final class Builder extends CommonBuilder<FollowCameraSet, FollowCameraSet.Builder> implements FollowCameraSet.Builder {
            private final GeyserCameraPreset.Follow preset;
            private Vector2f viewOffset;
            private Vector3f entityOffset;
            private GeyserEntity attachedTo;

            public Builder(FollowPreset preset) {
                this.preset = requireGeyser(preset, GeyserCameraPreset.Follow.class);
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
            public Builder attachTo(GeyserEntity entity) {
                this.attachedTo = Objects.requireNonNull(entity, "entity cannot be null!");
                return this;
            }

            @Override
            public Follow build() {
                return new Follow(preset, viewOffset, entityOffset, easeType, easeSeconds, fade, attachedTo, fov, fovEaseType, fovEaseSeconds);
            }
        }
    }

    record Perspective(
        GeyserCameraPreset.Perspective preset,
        @Nullable CameraEaseType easeType,
        float easeSeconds,
        @Nullable CameraFade fade,
        @Nullable Float fov,
        @Nullable CameraEaseType fovEaseType,
        float fovEaseSeconds
    ) implements GeyserCameraSet, PerspectiveCameraSet {

        @Override
        public Perspective withoutBindings() {
            return new Perspective(preset, easeType, easeSeconds, null, fov, fovEaseType, fovEaseSeconds);
        }

        public static final class Builder extends CommonBuilder<PerspectiveCameraSet, PerspectiveCameraSet.Builder> implements PerspectiveCameraSet.Builder {
            private final GeyserCameraPreset.Perspective preset;

            public Builder(PerspectivePreset preset) {
                this.preset = requireGeyser(preset, GeyserCameraPreset.Perspective.class);
            }

            @Override
            public Perspective build() {
                return new Perspective(preset, easeType, easeSeconds, fade, fov, fovEaseType, fovEaseSeconds);
            }
        }
    }

    /**
     * What every kind of set has.
     */
    abstract class CommonBuilder<S extends CameraSet, B extends CameraSet.Builder<S, B>> implements CameraSet.Builder<S, B> {
        protected CameraEaseType easeType;
        protected float easeSeconds;
        protected CameraFade fade;
        protected Float fov;
        protected CameraEaseType fovEaseType;
        protected float fovEaseSeconds;

        @SuppressWarnings("unchecked")
        private B self() {
            return (B) this;
        }

        @Override
        public B ease(CameraEaseType type, float seconds) {
            Objects.requireNonNull(type, "ease type cannot be null!");
            this.easeSeconds = CameraValidation.nonNegative(seconds, "ease seconds");
            this.easeType = type;
            return self();
        }

        @Override
        public B fade(CameraFade fade) {
            this.fade = Objects.requireNonNull(fade, "fade cannot be null!");
            return self();
        }

        @Override
        public B fov(float fov) {
            this.fov = CameraValidation.fov(fov);
            this.fovEaseType = null;
            this.fovEaseSeconds = 0;
            return self();
        }

        @Override
        public B fov(float fov, CameraEaseType type, float seconds) {
            Objects.requireNonNull(type, "fov ease type cannot be null!");
            CameraValidation.nonNegative(seconds, "fov ease seconds");
            this.fov = CameraValidation.fov(fov);
            this.fovEaseType = type;
            this.fovEaseSeconds = seconds;
            return self();
        }
    }
}
