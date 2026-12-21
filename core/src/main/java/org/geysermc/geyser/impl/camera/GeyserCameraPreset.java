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
import org.geysermc.geyser.api.bedrock.camera.preset.BoomPreset;
import org.geysermc.geyser.api.bedrock.camera.CameraAudioListener;
import org.geysermc.geyser.api.bedrock.camera.CameraControlScheme;
import org.geysermc.geyser.api.bedrock.camera.preset.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FollowPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.geysermc.geyser.api.bedrock.camera.preset.OrbitPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.PerspectivePreset;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.impl.IdentifierImpl;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A preset of one kind. The kind is the class, so the API only lets each kind be used where it works.
 */
public abstract sealed class GeyserCameraPreset implements CameraPreset
    permits GeyserCameraPreset.Perspective, GeyserCameraPreset.Free, GeyserCameraPreset.Follow {

    public static final Perspective FIRST_PERSON = new Perspective(builtIn("first_person"), null);
    public static final Perspective THIRD_PERSON = new Perspective(builtIn("third_person"), null);
    public static final Perspective THIRD_PERSON_FRONT = new Perspective(builtIn("third_person_front"), null);
    public static final Free FREE = new Free(builtIn("free"), null);
    public static final Orbit FOLLOW_ORBIT = new Orbit(builtIn("follow_orbit"), null);
    public static final Boom FIXED_BOOM = new Boom(builtIn("fixed_boom"), null);

    private static final Map<Identifier, GeyserCameraPreset> BUILT_INS = Stream.of(FIRST_PERSON, THIRD_PERSON, THIRD_PERSON_FRONT, FREE, FOLLOW_ORBIT, FIXED_BOOM)
        .collect(Collectors.toUnmodifiableMap(CameraPreset::identifier, Function.identity()));

    private final CameraPresetData data;

    private GeyserCameraPreset(CameraPresetData data) {
        this.data = data;
    }

    private static CameraPresetData builtIn(String path) {
        return CameraPresetData.builtIn(IdentifierImpl.of("minecraft", path));
    }

    /**
     * Gets a built-in preset for {@code CameraPresets}.
     */
    public static <T extends CameraPreset> T builtIn(Class<T> kind, Identifier identifier) {
        return kind.cast(Objects.requireNonNull(BUILT_INS.get(identifier), "Unknown built-in camera preset " + identifier));
    }

    public static boolean isBuiltIn(GeyserCameraPreset preset) {
        return BUILT_INS.get(preset.identifier()) == preset;
    }

    /**
     * Gets the handle of one of Geyser's own geyser:free_* presets, which are not part of the API.
     */
    static Free geyserFree(Identifier identifier) {
        return new Free(CameraPresetData.builtIn(identifier), null);
    }

    public CameraPresetData data() {
        return data;
    }

    @Override
    public Identifier identifier() {
        return data.identifier();
    }

    @Override
    public abstract @Nullable GeyserCameraPreset parent();

    @Override
    public @Nullable CameraAudioListener audioListener() {
        return data.audioListener();
    }

    @Override
    public @Nullable Boolean renderPlayerEffects() {
        return data.renderPlayerEffects();
    }

    @Override
    public @Nullable CameraControlScheme controlScheme() {
        return data.controlScheme();
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof GeyserCameraPreset other && other.getClass() == getClass()
            && data.equals(other.data) && Objects.equals(parent(), other.parent()));
    }

    @Override
    public int hashCode() {
        return data.hashCode();
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "[" + data + "]";
    }

    public static final class Perspective extends GeyserCameraPreset implements PerspectivePreset {
        private final @Nullable Perspective parent;

        Perspective(CameraPresetData data, @Nullable Perspective parent) {
            super(data);
            this.parent = parent;
        }

        @Override
        public @Nullable Perspective parent() {
            return parent;
        }
    }

    public static final class Free extends GeyserCameraPreset implements FreePreset {
        private final @Nullable Free parent;

        Free(CameraPresetData data, @Nullable Free parent) {
            super(data);
            this.parent = parent;
        }

        @Override
        public @Nullable Free parent() {
            return parent;
        }

        @Override
        public @Nullable Vector3f position() {
            return data().position();
        }

        @Override
        public @Nullable Vector2f rotation() {
            return data().rotation();
        }

        @Override
        public @Nullable Float lookAtRotationSpeed() {
            return data().lookAtRotationSpeed();
        }

        @Override
        public @Nullable Boolean snapToLookAtTarget() {
            return data().snapToLookAtTarget();
        }

        @Override
        public @Nullable Vector2f horizontalLookAtLimit() {
            return data().horizontalLookAtLimit();
        }

        @Override
        public @Nullable Vector2f verticalLookAtLimit() {
            return data().verticalLookAtLimit();
        }

        @Override
        public @Nullable Boolean continueLookingAt() {
            return data().continueLookingAt();
        }
    }

    /**
     * Offsets, which both kinds of follow preset have.
     */
    public abstract static sealed class Follow extends GeyserCameraPreset implements FollowPreset permits Orbit, Boom {
        private Follow(CameraPresetData data) {
            super(data);
        }

        @Override
        public abstract @Nullable Follow parent();

        @Override
        public @Nullable Vector2f viewOffset() {
            return data().viewOffset();
        }

        @Override
        public @Nullable Vector3f entityOffset() {
            return data().entityOffset();
        }
    }

    public static final class Orbit extends Follow implements OrbitPreset {
        private final @Nullable Orbit parent;

        Orbit(CameraPresetData data, @Nullable Orbit parent) {
            super(data);
            this.parent = parent;
        }

        @Override
        public @Nullable Orbit parent() {
            return parent;
        }

        @Override
        public @Nullable Float radius() {
            return data().radius();
        }

        @Override
        public @Nullable Vector2f startingRotation() {
            return data().startingRotation();
        }
    }

    public static final class Boom extends Follow implements BoomPreset {
        private final @Nullable Boom parent;

        Boom(CameraPresetData data, @Nullable Boom parent) {
            super(data);
            this.parent = parent;
        }

        @Override
        public @Nullable Boom parent() {
            return parent;
        }
    }
}
