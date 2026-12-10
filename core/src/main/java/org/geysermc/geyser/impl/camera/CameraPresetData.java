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
import org.geysermc.geyser.api.util.Identifier;

import java.util.Objects;

/**
 * The values of a camera preset. A preset handle of each kind ({@link GeyserCameraPreset}) holds one.
 *
 * @param parent the parent's identifier, or null for a built-in preset
 */
public record CameraPresetData(
    Identifier identifier,
    @Nullable Identifier parent,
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
) {

    /**
     * Fills in the values this preset inherits from a custom parent and makes it a direct child of the parent's root.
     * The client takes the values of the built-in root instead of those of a custom parent (1.26.70).
     * <p>
     * The starting rotation is never inherited, so a child does not turn the player unless it asks to.
     *
     * @param parent the custom parent, already resolved this way
     */
    CameraPresetData inheriting(CameraPresetData parent) {
        return new CameraPresetData(identifier, parent.parent(),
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

    static CameraPresetData builtIn(Identifier identifier) {
        return new CameraPresetData(identifier, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static <T> @Nullable T or(@Nullable T value, @Nullable T inherited) {
        return value != null ? value : inherited;
    }

    public org.cloudburstmc.protocol.bedrock.data.camera.CameraPreset toBedrock() {
        var builder = org.cloudburstmc.protocol.bedrock.data.camera.CameraPreset.builder()
            .identifier(identifier.toString())
            .parentPreset(Objects.requireNonNull(parent, "built-in presets are not sent").toString())
            .pos(position)
            .viewOffset(viewOffset)
            // The client reads X the other way round here than in a set, where it goes the same way as the view offset (1.26.70)
            .entityOffset(entityOffset == null ? null : entityOffset.mul(-1, 1, 1))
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
            // The client turns the player to Java yaw 90 for a starting rotation yaw of 0 (1.26.70)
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
}
