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
import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimationRegisterException;
import org.geysermc.geyser.api.bedrock.camera.CameraPresetRegisterException;
import org.geysermc.geyser.api.bedrock.camera.CameraPresets;
import org.geysermc.geyser.api.bedrock.camera.CameraSplineType;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.event.type.SessionDefineCameraPresetsEventImpl;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GeyserCameraPresetTest {

    @Test
    void valuesTheClientUsesAreAccepted() {
        GeyserMockContext.mockContext(() -> new GeyserCameraPreset.Builder(Identifier.of("test", "preset"))
            .radius(0f)
            .radius(150f)
            .horizontalLookAtLimit(Vector2f.from(200, 200))
            .verticalLookAtLimit(Vector2f.from(100, 170))
            .lookAtRotationSpeed(0f));
    }

    @Test
    void valuesTheClientChangesOrIgnoresAreRejected() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset.Builder builder = new GeyserCameraPreset.Builder(Identifier.of("test", "preset"));
            assertThrows(IllegalArgumentException.class, () -> builder.radius(-1f));
            assertThrows(IllegalArgumentException.class, () -> builder.rotation(120, 0));
            assertThrows(IllegalArgumentException.class, () -> builder.startingRotation(120, 0));
            assertThrows(IllegalArgumentException.class, () -> builder.horizontalLookAtLimit(Vector2f.from(-30, 30)));
            assertThrows(IllegalArgumentException.class, () -> builder.verticalLookAtLimit(Vector2f.from(120, 45)));
            assertThrows(IllegalArgumentException.class, () -> builder.verticalLookAtLimit(Vector2f.from(0, 190)));
            assertThrows(IllegalArgumentException.class, () -> builder.lookAtRotationSpeed(-5f));
        });
    }

    @Test
    void registrationRejectsUnknownParentsAndTakenIdentifiers() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset orbit = (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", "orbit"))
                .parent(CameraPresets.FOLLOW_ORBIT)
                .build();
            GeyserCameraPreset orphan = (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", "orphan"))
                .parent(Identifier.of("test", "missing"))
                .build();

            CameraPresetRegistry.create(List.of(orbit));
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(orphan)));
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(orbit, orbit)));

            GeyserCameraPreset ownParent = (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", "loop"))
                .parent(Identifier.of("test", "loop"))
                .build();
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(ownParent)));
        });
    }

    @Test
    void geysersOwnPresetsCannotBeParents() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset child = (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", "child"))
                .parent(Identifier.of("geyser", "free_audio"))
                .build();
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(child)));
        });
    }

    @Test
    void aChildTakesItsParentsValuesButNotTheStartingRotation() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset parent = (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", "parent"))
                .parent(CameraPresets.FOLLOW_ORBIT)
                .radius(4)
                .startingRotation(10, 20)
                .build();
            GeyserCameraPreset child = (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", "child"))
                .parent(Identifier.of("test", "parent"))
                .build();

            GeyserCameraPreset resolved = CameraPresetRegistry.create(List.of(parent, child)).get(child.identifier()).preset();
            assertEquals(4f, resolved.radius());
            assertEquals(CameraPresets.FOLLOW_ORBIT, resolved.parent(), "The client ignores the values of a custom parent (1.26.60)");
            assertNull(resolved.startingRotation());
        });
    }

    private static GeyserCameraPreset preset(String path, Identifier parent) {
        return (GeyserCameraPreset) new GeyserCameraPreset.Builder(Identifier.of("test", path)).parent(parent).build();
    }

    private static CameraAnimation animation(Identifier preset) {
        GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(CameraSplineType.LINEAR, 2);
        for (int i = 0; i < 3; i++) {
            builder.point(Vector3f.from(i, 64, 0));
        }
        return builder.rotation(0, 0, 0, 0).preset(preset).build();
    }

    @Test
    void theEventRejectsDuplicatesAndUnknownParents() {
        GeyserMockContext.mockContext(context -> {
            SessionDefineCameraPresetsEventImpl event = new SessionDefineCameraPresetsEventImpl(context.mock(GeyserSession.class));
            GeyserCameraPreset orbit = preset("orbit", CameraPresets.FOLLOW_ORBIT);
            event.register(orbit);
            event.register(preset("closer_orbit", orbit.identifier()));

            assertThrows(CameraPresetRegisterException.class, () -> event.register(orbit));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(preset("orbit", CameraPresets.FREE)));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(preset("orphan", Identifier.of("test", "missing"))));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(preset("audio", Identifier.of("geyser", "free_audio"))));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(
                new GeyserCameraPreset.Builder(Identifier.of("geyser", "free_audio")).parent(CameraPresets.FREE).build()));
            assertEquals(2, event.presets().size());
        });
    }

    @Test
    void theEventOnlyTakesAnimationsOnAFreePreset() {
        GeyserMockContext.mockContext(context -> {
            SessionDefineCameraPresetsEventImpl event = new SessionDefineCameraPresetsEventImpl(context.mock(GeyserSession.class));
            GeyserCameraPreset free = preset("free", CameraPresets.FREE);
            GeyserCameraPreset orbit = preset("orbit", CameraPresets.FOLLOW_ORBIT);
            event.register(free);
            event.register(preset("still_free", free.identifier()));
            event.register(orbit);

            event.register(Identifier.of("test", "flight"), animation(CameraPresets.FREE));
            event.register(Identifier.of("test", "custom_flight"), animation(Identifier.of("test", "still_free")));
            assertThrows(CameraAnimationRegisterException.class, () -> event.register(Identifier.of("test", "flight"), animation(CameraPresets.FREE)));
            assertThrows(CameraAnimationRegisterException.class, () -> event.register(Identifier.of("test", "orbit_flight"), animation(orbit.identifier())));
            assertThrows(CameraAnimationRegisterException.class, () -> event.register(Identifier.of("test", "lost_flight"), animation(Identifier.of("test", "missing"))));
            assertEquals(2, event.animations().size());
        });
    }
}
