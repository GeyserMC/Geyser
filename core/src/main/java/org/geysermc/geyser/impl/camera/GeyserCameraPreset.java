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
import org.cloudburstmc.protocol.bedrock.data.ControlScheme;
import org.cloudburstmc.protocol.common.util.OptionalBoolean;
import org.geysermc.geyser.api.bedrock.camera.CameraAudioListener;
import org.geysermc.geyser.api.bedrock.camera.CameraControlScheme;
import org.geysermc.geyser.api.bedrock.camera.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.CameraPresets;
import org.geysermc.geyser.api.util.Identifier;

import java.util.Objects;

public record GeyserCameraPreset(
    Identifier identifier,
    Identifier parent,
    @Nullable Vector3f position,
    @Nullable Vector2f rotation,
    @Nullable Vector2f viewOffset,
    @Nullable Vector3f entityOffset,
    @Nullable Float radius,
    @Nullable CameraAudioListener audioListener,
    @Nullable Boolean renderPlayerEffects,
    @Nullable Float lookAtRotationSpeed,
    @Nullable Boolean snapToLookAtTarget,
    @Nullable Vector2f horizontalLookAtLimit,
    @Nullable Vector2f verticalLookAtLimit,
    @Nullable Boolean continueLookingAt,
    @Nullable CameraControlScheme controlScheme,
    @Nullable Vector2f startingRotation
) implements CameraPreset {

    /**
     * Fills in the values this preset inherits from a custom parent and makes it a direct child of the parent's root.
     * The client takes the values of the built-in root instead of those of a custom parent (1.26.60).
     * <p>
     * The starting rotation is never inherited, so a child does not turn the player unless it asks to.
     *
     * @param parent the custom parent, already resolved this way
     */
    GeyserCameraPreset inheriting(GeyserCameraPreset parent) {
        return new GeyserCameraPreset(identifier, parent.parent(),
            or(position, parent.position()),
            or(rotation, parent.rotation()),
            or(viewOffset, parent.viewOffset()),
            or(entityOffset, parent.entityOffset()),
            or(radius, parent.radius()),
            or(audioListener, parent.audioListener()),
            or(renderPlayerEffects, parent.renderPlayerEffects()),
            or(lookAtRotationSpeed, parent.lookAtRotationSpeed()),
            or(snapToLookAtTarget, parent.snapToLookAtTarget()),
            or(horizontalLookAtLimit, parent.horizontalLookAtLimit()),
            or(verticalLookAtLimit, parent.verticalLookAtLimit()),
            or(continueLookingAt, parent.continueLookingAt()),
            or(controlScheme, parent.controlScheme()),
            startingRotation);
    }

    private static <T> @Nullable T or(@Nullable T value, @Nullable T inherited) {
        return value != null ? value : inherited;
    }

    public org.cloudburstmc.protocol.bedrock.data.camera.CameraPreset toBedrock() {
        var builder = org.cloudburstmc.protocol.bedrock.data.camera.CameraPreset.builder()
            .identifier(identifier.toString())
            .parentPreset(parent.toString())
            .pos(position)
            .viewOffset(viewOffset)
            .entityOffset(entityOffset)
            .radius(radius)
            .rotationSpeed(lookAtRotationSpeed)
            .horizontalRotationLimit(horizontalLookAtLimit)
            .verticalRotationLimit(verticalLookAtLimit)
            // Never turn the player to the root preset's starting rotation; only to the one set here
            .applyInheritedStartingRotation(false);
        if (rotation != null) {
            builder.pitch(rotation.getX()).yaw(rotation.getY());
        }
        if (audioListener != null) {
            builder.listener(switch (audioListener) {
                case CAMERA -> org.cloudburstmc.protocol.bedrock.data.camera.CameraAudioListener.CAMERA;
                case PLAYER -> org.cloudburstmc.protocol.bedrock.data.camera.CameraAudioListener.PLAYER;
            });
        }
        if (renderPlayerEffects != null) {
            builder.playEffect(OptionalBoolean.of(renderPlayerEffects));
        }
        if (snapToLookAtTarget != null) {
            builder.snapToTarget(OptionalBoolean.of(snapToLookAtTarget));
        }
        if (continueLookingAt != null) {
            builder.continueTargeting(OptionalBoolean.of(continueLookingAt));
        }
        if (controlScheme != null) {
            builder.controlScheme(toBedrock(controlScheme));
        }
        if (startingRotation != null) {
            // The client turns the player to Java yaw 90 for a starting rotation yaw of 0 (1.26.60)
            builder.startingRotation(Vector2f.from(startingRotation.getX(), startingRotation.getY() - 90));
        }
        return builder.build();
    }

    static ControlScheme toBedrock(CameraControlScheme scheme) {
        return switch (scheme) {
            case LOCKED_PLAYER_RELATIVE_STRAFE -> ControlScheme.LOCKED_PLAYER_RELATIVE_STRAFE;
            case CAMERA_RELATIVE -> ControlScheme.CAMERA_RELATIVE;
            case CAMERA_RELATIVE_STRAFE -> ControlScheme.CAMERA_RELATIVE_STRAFE;
            case PLAYER_RELATIVE -> ControlScheme.PLAYER_RELATIVE;
            case PLAYER_RELATIVE_STRAFE -> ControlScheme.PLAYER_RELATIVE_STRAFE;
        };
    }

    public static class Builder implements CameraPreset.Builder {
        private final Identifier identifier;
        private Identifier parent = CameraPresets.FREE;
        private Vector3f position;
        private Vector2f rotation;
        private Vector2f viewOffset;
        private Vector3f entityOffset;
        private Float radius;
        private CameraAudioListener audioListener;
        private Boolean renderPlayerEffects;
        private Float lookAtRotationSpeed;
        private Boolean snapToLookAtTarget;
        private Vector2f horizontalLookAtLimit;
        private Vector2f verticalLookAtLimit;
        private Boolean continueLookingAt;
        private CameraControlScheme controlScheme;
        private Vector2f startingRotation;

        public Builder(Identifier identifier) {
            Objects.requireNonNull(identifier, "identifier cannot be null!");
            if (identifier.vanilla()) {
                throw new IllegalArgumentException("Custom camera presets cannot use the minecraft namespace: " + identifier);
            }
            this.identifier = identifier;
        }

        @Override
        public Builder parent(Identifier parent) {
            this.parent = Objects.requireNonNull(parent, "parent cannot be null!");
            return this;
        }

        @Override
        public Builder position(Vector3f position) {
            this.position = CameraValidation.finite(Objects.requireNonNull(position, "position cannot be null!"), "position");
            return this;
        }

        @Override
        public Builder rotation(float pitch, float yaw) {
            // Checked like a set's rotation, since Geyser sends this one with every set of the preset
            this.rotation = CameraValidation.rotation(Vector2f.from(pitch, yaw), "rotation");
            return this;
        }

        @Override
        public Builder viewOffset(Vector2f viewOffset) {
            this.viewOffset = CameraValidation.finite(Objects.requireNonNull(viewOffset, "viewOffset cannot be null!"), "viewOffset");
            return this;
        }

        @Override
        public Builder entityOffset(Vector3f entityOffset) {
            this.entityOffset = CameraValidation.finite(Objects.requireNonNull(entityOffset, "entityOffset cannot be null!"), "entityOffset");
            return this;
        }

        @Override
        public Builder radius(float radius) {
            // A negative radius turns the player around, then the camera sits as far behind them as the positive one (1.26.60)
            this.radius = CameraValidation.nonNegative(radius, "radius");
            return this;
        }

        @Override
        public Builder audioListener(CameraAudioListener audioListener) {
            this.audioListener = Objects.requireNonNull(audioListener, "audioListener cannot be null!");
            return this;
        }

        @Override
        public Builder renderPlayerEffects(boolean renderPlayerEffects) {
            this.renderPlayerEffects = renderPlayerEffects;
            return this;
        }

        @Override
        public Builder lookAtRotationSpeed(float speed) {
            // A negative speed tracks at once, the same as zero (1.26.60)
            this.lookAtRotationSpeed = CameraValidation.nonNegative(speed, "lookAtRotationSpeed");
            return this;
        }

        @Override
        public Builder snapToLookAtTarget(boolean snap) {
            this.snapToLookAtTarget = snap;
            return this;
        }

        @Override
        public Builder horizontalLookAtLimit(Vector2f limit) {
            CameraValidation.finite(Objects.requireNonNull(limit, "limit cannot be null!"), "horizontalLookAtLimit");
            // A negative angle shrinks the window from the other side (1.26.60)
            if (limit.getX() < 0 || limit.getY() < 0) {
                throw new IllegalArgumentException("horizontalLookAtLimit must be two angles of zero or more, got " + limit);
            }
            this.horizontalLookAtLimit = limit;
            return this;
        }

        @Override
        public Builder verticalLookAtLimit(Vector2f limit) {
            CameraValidation.finite(Objects.requireNonNull(limit, "limit cannot be null!"), "verticalLookAtLimit");
            // A range, not two amounts as Mojang's docs say. A reversed one never looks at anything, and angles past 0
            // or 180 act like 0 and 180 (1.26.60)
            if (limit.getX() < 0 || limit.getX() > limit.getY() || limit.getY() > 180) {
                throw new IllegalArgumentException("verticalLookAtLimit must be a lowest and highest angle from 0 to 180, got " + limit);
            }
            this.verticalLookAtLimit = limit;
            return this;
        }

        @Override
        public Builder continueLookingAt(boolean continueLookingAt) {
            this.continueLookingAt = continueLookingAt;
            return this;
        }

        @Override
        public Builder controlScheme(CameraControlScheme controlScheme) {
            this.controlScheme = Objects.requireNonNull(controlScheme, "controlScheme cannot be null!");
            return this;
        }

        @Override
        public Builder startingRotation(float pitch, float yaw) {
            this.startingRotation = CameraValidation.rotation(Vector2f.from(pitch, yaw), "startingRotation");
            return this;
        }

        @Override
        public CameraPreset build() {
            return new GeyserCameraPreset(identifier, parent, position, rotation, viewOffset, entityOffset, radius, audioListener,
                renderPlayerEffects, lookAtRotationSpeed, snapToLookAtTarget, horizontalLookAtLimit, verticalLookAtLimit,
                continueLookingAt, controlScheme, startingRotation);
        }
    }
}
