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
import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimationRegisterException;
import org.geysermc.geyser.api.bedrock.camera.preset.CameraPresetRegisterException;
import org.geysermc.geyser.api.bedrock.camera.CameraSplineType;
import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.geysermc.geyser.api.bedrock.camera.preset.OrbitPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.PerspectivePreset;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.event.type.SessionDefineCameraPresetsEventImpl;
import org.geysermc.geyser.impl.IdentifierImpl;
import org.geysermc.geyser.registry.loader.ProviderRegistryLoader;
import org.geysermc.geyser.registry.provider.ProviderSupplier;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GeyserCameraPresetTest {

    private static Identifier id(String path) {
        return Identifier.of("test", path);
    }

    private static GeyserCameraPreset orbit(String path) {
        return (GeyserCameraPreset) new GeyserCameraPresetBuilder.Orbit(id(path)).build();
    }

    @Test
    void valuesTheClientUsesAreAccepted() {
        GeyserMockContext.mockContext(() -> {
            new GeyserCameraPresetBuilder.Orbit(id("orbit"))
                .radius(0f)
                .radius(150f);
            new GeyserCameraPresetBuilder.Free(id("free"))
                .horizontalLookAtLimit(Vector2f.from(200, 200))
                .verticalLookAtLimit(Vector2f.from(100, 170))
                .lookAtRotationSpeed(0f);
        });
    }

    @Test
    void valuesTheClientChangesOrIgnoresAreRejected() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPresetBuilder.Orbit orbit = new GeyserCameraPresetBuilder.Orbit(id("orbit"));
            assertThrows(IllegalArgumentException.class, () -> orbit.radius(-1f));
            assertThrows(IllegalArgumentException.class, () -> orbit.startingRotation(120, 0));

            GeyserCameraPresetBuilder.Free free = new GeyserCameraPresetBuilder.Free(id("free"));
            assertThrows(IllegalArgumentException.class, () -> free.rotation(120, 0));
            assertThrows(IllegalArgumentException.class, () -> free.horizontalLookAtLimit(Vector2f.from(-30, 30)));
            assertThrows(IllegalArgumentException.class, () -> free.verticalLookAtLimit(Vector2f.from(120, 45)));
            assertThrows(IllegalArgumentException.class, () -> free.verticalLookAtLimit(Vector2f.from(0, 190)));
            assertThrows(IllegalArgumentException.class, () -> free.lookAtRotationSpeed(-5f));
        });
    }

    @Test
    void customPresetsCannotTakeTheMinecraftNamespace() {
        GeyserMockContext.mockContext(() -> assertThrows(IllegalArgumentException.class,
            () -> new GeyserCameraPresetBuilder.Free(Identifier.of("minecraft", "free"))));
    }

    @Test
    void registrationRejectsUnknownParentsAndTakenIdentifiers() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset orbit = orbit("orbit");
            GeyserCameraPreset orphan = (GeyserCameraPreset) new GeyserCameraPresetBuilder.Orbit(id("orphan"))
                .parent((OrbitPreset) orbit("missing"))
                .build();

            CameraPresetRegistry.create(List.of(orbit));
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(orphan)));
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(orbit, orbit)));
        });
    }

    @Test
    void theParentHasToBeTheRegisteredPresetItself() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset parent = (GeyserCameraPreset) new GeyserCameraPresetBuilder.Orbit(id("parent")).radius(4).build();
            OrbitPreset sameIdentifier = new GeyserCameraPresetBuilder.Orbit(id("parent")).radius(5).build();
            GeyserCameraPreset child = (GeyserCameraPreset) new GeyserCameraPresetBuilder.Orbit(id("child")).parent(sameIdentifier).build();
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(parent, child)));

            // An equal preset built again is the same preset
            OrbitPreset equal = new GeyserCameraPresetBuilder.Orbit(id("parent")).radius(4).build();
            GeyserCameraPreset twin = (GeyserCameraPreset) new GeyserCameraPresetBuilder.Orbit(id("twin")).parent(equal).build();
            CameraPresetRegistry.create(List.of(parent, twin));

            // The same values under another parent are another preset
            assertNotEquals(twin, new GeyserCameraPresetBuilder.Orbit(id("twin")).parent(sameIdentifier).build());
        });
    }

    @Test
    void geysersOwnPresetsCannotBeParents() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset child = (GeyserCameraPreset) new GeyserCameraPresetBuilder.Free(id("child"))
                .parent(GeyserCameraPreset.geyserFree(Identifier.of("geyser", "free_audio")))
                .build();
            assertThrows(CameraPresetRegisterException.class, () -> CameraPresetRegistry.create(List.of(child)));
        });
    }

    @Test
    void aChildTakesItsParentsValuesButNotTheStartingRotation() {
        GeyserMockContext.mockContext(() -> {
            OrbitPreset parent = new GeyserCameraPresetBuilder.Orbit(id("parent"))
                .radius(4)
                .startingRotation(10, 20)
                .build();
            OrbitPreset child = new GeyserCameraPresetBuilder.Orbit(id("child"))
                .parent(parent)
                .build();

            CameraPresetData resolved = CameraPresetRegistry.create(List.of((GeyserCameraPreset) parent, (GeyserCameraPreset) child))
                .get(child.identifier()).preset();
            assertEquals(4f, resolved.radius());
            assertEquals(GeyserCameraPreset.FOLLOW_ORBIT.identifier(), resolved.parent(), "The client ignores the values of a custom parent (1.26.70)");
            assertNull(resolved.startingRotation());
        });
    }

    @Test
    void aPresetsEntityOffsetIsSentTheWayASetMeansIt() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraPreset preset = (GeyserCameraPreset) new GeyserCameraPresetBuilder.Orbit(id("orbit"))
                .entityOffset(Vector3f.from(2, 1, 3))
                .build();
            assertEquals(Vector3f.from(-2, 1, 3), preset.data().toBedrock().getEntityOffset());
        });
    }

    private static CameraAnimation animation(FreePreset preset) {
        GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(preset, CameraSplineType.LINEAR, 2);
        for (int i = 0; i < 3; i++) {
            builder.point(Vector3f.from(i, 64, 0));
        }
        return builder.rotation(0, 0, 0, 0).build();
    }

    @Test
    void theEventRejectsDuplicatesAndUnknownParents() {
        GeyserMockContext.mockContext(context -> {
            SessionDefineCameraPresetsEventImpl event = new SessionDefineCameraPresetsEventImpl(context.mock(GeyserSession.class));
            GeyserCameraPreset orbit = orbit("orbit");
            event.register(orbit);
            event.register(new GeyserCameraPresetBuilder.Orbit(id("closer_orbit")).parent((OrbitPreset) orbit).build());

            assertThrows(CameraPresetRegisterException.class, () -> event.register(orbit));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(new GeyserCameraPresetBuilder.Free(id("orbit")).build()));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(
                new GeyserCameraPresetBuilder.Orbit(id("orphan")).parent((OrbitPreset) orbit("missing")).build()));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(
                new GeyserCameraPresetBuilder.Orbit(id("closest_orbit")).parent(new GeyserCameraPresetBuilder.Orbit(id("orbit")).radius(2).build()).build()));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(
                new GeyserCameraPresetBuilder.Free(id("audio")).parent(GeyserCameraPreset.geyserFree(Identifier.of("geyser", "free_audio"))).build()));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(
                new GeyserCameraPresetBuilder.Free(Identifier.of("geyser", "free_audio")).build()));
            assertThrows(CameraPresetRegisterException.class, () -> event.register(GeyserCameraPreset.FREE));
            assertEquals(2, event.presets().size());
        });
    }

    @Test
    void theEventOnlyTakesAnimationsOnARegisteredPreset() {
        GeyserMockContext.mockContext(context -> {
            SessionDefineCameraPresetsEventImpl event = new SessionDefineCameraPresetsEventImpl(context.mock(GeyserSession.class));
            FreePreset free = new GeyserCameraPresetBuilder.Free(id("free")).build();
            FreePreset stillFree = new GeyserCameraPresetBuilder.Free(id("still_free")).parent(free).build();
            event.register(free);
            event.register(stillFree);

            event.register(id("flight"), animation(GeyserCameraPreset.FREE));
            event.register(id("custom_flight"), animation(stillFree));
            assertThrows(CameraAnimationRegisterException.class, () -> event.register(id("flight"), animation(GeyserCameraPreset.FREE)));
            assertThrows(CameraAnimationRegisterException.class, () -> event.register(id("lost_flight"),
                animation(new GeyserCameraPresetBuilder.Free(id("missing")).build())));
            assertThrows(CameraAnimationRegisterException.class, () -> event.register(id("other_flight"),
                animation(new GeyserCameraPresetBuilder.Free(id("free")).rotation(10, 0).build())));
            assertEquals(2, event.animations().size());
        });
    }

    @Test
    void theApiGetsGeysersBuiltInPresets() {
        Map<Class<?>, ProviderSupplier> providers = new ProviderRegistryLoader().load(new IdentityHashMap<>());
        assertSame(GeyserCameraPreset.FIRST_PERSON, providers.get(PerspectivePreset.class).create(IdentifierImpl.of("minecraft", "first_person")));
        assertSame(GeyserCameraPreset.THIRD_PERSON, providers.get(PerspectivePreset.class).create(IdentifierImpl.of("minecraft", "third_person")));
        assertSame(GeyserCameraPreset.THIRD_PERSON_FRONT, providers.get(PerspectivePreset.class).create(IdentifierImpl.of("minecraft", "third_person_front")));
        assertSame(GeyserCameraPreset.FREE, providers.get(FreePreset.class).create(IdentifierImpl.of("minecraft", "free")));
        assertSame(GeyserCameraPreset.FOLLOW_ORBIT, providers.get(OrbitPreset.class).create(IdentifierImpl.of("minecraft", "follow_orbit")));
        assertSame(GeyserCameraPreset.FIXED_BOOM, providers.get(BoomPreset.class).create(IdentifierImpl.of("minecraft", "fixed_boom")));
    }
}
