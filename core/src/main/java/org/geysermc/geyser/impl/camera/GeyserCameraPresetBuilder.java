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
import org.cloudburstmc.math.vector.Vector3f;
import org.geysermc.geyser.api.bedrock.camera.preset.BoomPreset;
import org.geysermc.geyser.api.bedrock.camera.CameraAudioListener;
import org.geysermc.geyser.api.bedrock.camera.CameraControlScheme;
import org.geysermc.geyser.api.bedrock.camera.preset.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FollowPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.geysermc.geyser.api.bedrock.camera.preset.OrbitPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.PerspectivePreset;
import org.geysermc.geyser.api.util.Identifier;

import java.util.Objects;

/**
 * The builders of each kind of preset. Values every kind has live here; the rest in the builder of the kind.
 */
public abstract class GeyserCameraPresetBuilder<P extends CameraPreset, B extends CameraPreset.Builder<P, B>> implements CameraPreset.Builder<P, B> {
    protected final Identifier identifier;
    protected GeyserCameraPreset parent;
    protected Vector3f position;
    protected Vector2f rotation;
    protected Vector2f viewOffset;
    protected Vector3f entityOffset;
    protected Float radius;
    private CameraAudioListener audioListener;
    private Boolean renderPlayerEffects;
    protected Float lookAtRotationSpeed;
    protected Boolean snapToLookAtTarget;
    protected Vector2f horizontalLookAtLimit;
    protected Vector2f verticalLookAtLimit;
    protected Boolean continueLookingAt;
    private CameraControlScheme controlScheme;
    protected Vector2f startingRotation;

    GeyserCameraPresetBuilder(Identifier identifier, GeyserCameraPreset parent) {
        Objects.requireNonNull(identifier, "identifier cannot be null!");
        if (identifier.vanilla()) {
            throw new IllegalArgumentException("Custom camera presets cannot use the minecraft namespace: " + identifier);
        }
        this.identifier = identifier;
        this.parent = parent;
    }

    @SuppressWarnings("unchecked")
    protected B self() {
        return (B) this;
    }

    /**
     * Presets built outside Geyser cannot be resolved; this rejects them.
     */
    protected static <T extends GeyserCameraPreset> T requireGeyser(Object preset, Class<T> kind) {
        Objects.requireNonNull(preset, "preset cannot be null!");
        if (!kind.isInstance(preset)) {
            throw new IllegalArgumentException("Camera presets must be created with their builder or taken from CameraPresets");
        }
        return kind.cast(preset);
    }

    @Override
    public B audioListener(CameraAudioListener audioListener) {
        this.audioListener = Objects.requireNonNull(audioListener, "audioListener cannot be null!");
        return self();
    }

    @Override
    public B renderPlayerEffects(boolean renderPlayerEffects) {
        this.renderPlayerEffects = renderPlayerEffects;
        return self();
    }

    @Override
    public B controlScheme(CameraControlScheme controlScheme) {
        this.controlScheme = Objects.requireNonNull(controlScheme, "controlScheme cannot be null!");
        return self();
    }

    protected CameraPresetData data() {
        return new CameraPresetData(identifier, parent.identifier(), position, rotation, viewOffset, entityOffset, radius, audioListener,
            renderPlayerEffects, lookAtRotationSpeed, snapToLookAtTarget, horizontalLookAtLimit, verticalLookAtLimit,
            continueLookingAt, controlScheme, startingRotation);
    }

    public static final class Perspective extends GeyserCameraPresetBuilder<PerspectivePreset, PerspectivePreset.Builder> implements PerspectivePreset.Builder {
        public Perspective(Identifier identifier, PerspectivePreset parent) {
            super(identifier, requireGeyser(parent, GeyserCameraPreset.Perspective.class));
        }

        @Override
        public PerspectivePreset build() {
            return new GeyserCameraPreset.Perspective(data(), (GeyserCameraPreset.Perspective) parent);
        }
    }

    public static final class Free extends GeyserCameraPresetBuilder<FreePreset, FreePreset.Builder> implements FreePreset.Builder {
        public Free(Identifier identifier) {
            super(identifier, GeyserCameraPreset.FREE);
        }

        @Override
        public Free parent(FreePreset parent) {
            this.parent = requireGeyser(parent, GeyserCameraPreset.Free.class);
            return this;
        }

        @Override
        public Free position(Vector3f position) {
            this.position = CameraValidation.finite(Objects.requireNonNull(position, "position cannot be null!"), "position");
            return this;
        }

        @Override
        public Free rotation(float pitch, float yaw) {
            // Checked like a set's rotation, since Geyser sends this one with every set of the preset
            this.rotation = CameraValidation.rotation(Vector2f.from(pitch, yaw), "rotation");
            return this;
        }

        @Override
        public Free lookAtRotationSpeed(float speed) {
            // A negative speed tracks at once, the same as zero (1.26.70)
            this.lookAtRotationSpeed = CameraValidation.nonNegative(speed, "lookAtRotationSpeed");
            return this;
        }

        @Override
        public Free snapToLookAtTarget(boolean snap) {
            this.snapToLookAtTarget = snap;
            return this;
        }

        @Override
        public Free horizontalLookAtLimit(Vector2f limit) {
            CameraValidation.finite(Objects.requireNonNull(limit, "limit cannot be null!"), "horizontalLookAtLimit");
            // A negative angle shrinks the window from the other side (1.26.70)
            if (limit.getX() < 0 || limit.getY() < 0) {
                throw new IllegalArgumentException("horizontalLookAtLimit must be two angles of zero or more, got " + limit);
            }
            this.horizontalLookAtLimit = limit;
            return this;
        }

        @Override
        public Free verticalLookAtLimit(Vector2f limit) {
            CameraValidation.finite(Objects.requireNonNull(limit, "limit cannot be null!"), "verticalLookAtLimit");
            // A range, not two amounts as Mojang's docs say. A reversed one never looks at anything, and angles past 0
            // or 180 act like 0 and 180 (1.26.70)
            if (limit.getX() < 0 || limit.getX() > limit.getY() || limit.getY() > 180) {
                throw new IllegalArgumentException("verticalLookAtLimit must be a lowest and highest angle from 0 to 180, got " + limit);
            }
            this.verticalLookAtLimit = limit;
            return this;
        }

        @Override
        public Free continueLookingAt(boolean continueLookingAt) {
            this.continueLookingAt = continueLookingAt;
            return this;
        }

        @Override
        public FreePreset build() {
            return new GeyserCameraPreset.Free(data(), (GeyserCameraPreset.Free) parent);
        }
    }

    /**
     * Offsets, which both kinds of follow preset have.
     */
    public abstract static class Follow<P extends FollowPreset, B extends FollowPreset.Builder<P, B>> extends GeyserCameraPresetBuilder<P, B> implements FollowPreset.Builder<P, B> {
        Follow(Identifier identifier, GeyserCameraPreset parent) {
            super(identifier, parent);
        }

        @Override
        public B viewOffset(Vector2f viewOffset) {
            this.viewOffset = CameraValidation.finite(Objects.requireNonNull(viewOffset, "viewOffset cannot be null!"), "viewOffset");
            return self();
        }

        @Override
        public B entityOffset(Vector3f entityOffset) {
            this.entityOffset = CameraValidation.finite(Objects.requireNonNull(entityOffset, "entityOffset cannot be null!"), "entityOffset");
            return self();
        }
    }

    public static final class Orbit extends Follow<OrbitPreset, OrbitPreset.Builder> implements OrbitPreset.Builder {
        public Orbit(Identifier identifier) {
            super(identifier, GeyserCameraPreset.FOLLOW_ORBIT);
        }

        @Override
        public Orbit parent(OrbitPreset parent) {
            this.parent = requireGeyser(parent, GeyserCameraPreset.Orbit.class);
            return this;
        }

        @Override
        public Orbit radius(float radius) {
            // A negative radius turns the player around, then the camera sits as far behind them as the positive one (1.26.70)
            this.radius = CameraValidation.nonNegative(radius, "radius");
            return this;
        }

        @Override
        public Orbit startingRotation(float pitch, float yaw) {
            this.startingRotation = CameraValidation.rotation(Vector2f.from(pitch, yaw), "startingRotation");
            return this;
        }

        @Override
        public OrbitPreset build() {
            return new GeyserCameraPreset.Orbit(data(), (GeyserCameraPreset.Orbit) parent);
        }
    }

    public static final class Boom extends Follow<BoomPreset, BoomPreset.Builder> implements BoomPreset.Builder {
        public Boom(Identifier identifier) {
            super(identifier, GeyserCameraPreset.FIXED_BOOM);
        }

        @Override
        public Boom parent(BoomPreset parent) {
            this.parent = requireGeyser(parent, GeyserCameraPreset.Boom.class);
            return this;
        }

        @Override
        public BoomPreset build() {
            return new GeyserCameraPreset.Boom(data(), (GeyserCameraPreset.Boom) parent);
        }
    }
}
