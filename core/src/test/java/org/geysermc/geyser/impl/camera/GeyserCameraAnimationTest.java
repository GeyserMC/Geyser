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
import org.cloudburstmc.protocol.bedrock.data.camera.CameraEase;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraSplineInstruction;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraProgressKeyFrame;
import org.geysermc.geyser.api.bedrock.camera.CameraRotationKeyFrame;
import org.geysermc.geyser.api.bedrock.camera.CameraSplineType;
import org.geysermc.geyser.registry.loader.ProviderRegistryLoader;
import org.geysermc.geyser.registry.provider.ProviderSupplier;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GeyserCameraAnimationTest {

    private static GeyserCameraAnimation.Builder path(CameraSplineType type, float duration, int points) {
        GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, type, duration);
        for (int i = 0; i < points; i++) {
            builder.point(Vector3f.from(i, 64, 0));
        }
        return builder;
    }

    @Test
    void progressCoversThePathWhenNoneIsGiven() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation animation = (GeyserCameraAnimation) path(CameraSplineType.CATMULL_ROM, 4, 4)
                .rotation(10, 20, 30, 0)
                .build();

            assertEquals(GeyserCameraPreset.FREE, animation.preset());
            assertEquals(List.of(new GeyserCameraProgressKeyFrame(0, 0, CameraEaseType.LINEAR), new GeyserCameraProgressKeyFrame(1, 4, CameraEaseType.LINEAR)),
                animation.progressKeyFrames());
            assertEquals(List.of(new GeyserCameraRotationKeyFrame(10, 20, 30, 0, CameraEaseType.LINEAR), new GeyserCameraRotationKeyFrame(10, 20, 30, 4, CameraEaseType.LINEAR)),
                animation.rotationKeyFrames());
        });
    }

    @Test
    void keyFramesArePinnedToBothEnds() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation animation = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 4, 3)
                .progress(0.5f, 1, CameraEaseType.EASE_IN_OUT_SINE)
                .rotation(0, 0, 0, 1)
                .rotation(0, 90, 0, 3)
                .build();

            assertEquals(List.of(
                new GeyserCameraProgressKeyFrame(0.5f, 0, CameraEaseType.EASE_IN_OUT_SINE),
                new GeyserCameraProgressKeyFrame(0.5f, 1, CameraEaseType.EASE_IN_OUT_SINE),
                new GeyserCameraProgressKeyFrame(0.5f, 4, CameraEaseType.EASE_IN_OUT_SINE)
            ), animation.progressKeyFrames());
            assertEquals(List.of(0f, 1f, 3f, 4f), animation.rotationKeyFrames().stream().map(CameraRotationKeyFrame::timeSeconds).toList());
        });
    }

    @Test
    void framesAlreadyAtTheEndsAreNotCopied() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation animation = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 2, 3)
                .progress(0, 0)
                .progress(1, 2)
                .rotation(0, 0, 0, 0)
                .rotation(0, 0, 360, 2)
                .build();

            assertEquals(2, animation.progressKeyFrames().size());
            assertEquals(2, animation.rotationKeyFrames().size());
        });
    }

    @Test
    void splineUsesBedrockRotations() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation animation = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 2, 3)
                .rotation(10, 30, 45, 0, CameraEaseType.EASE_OUT_BACK)
                .build();
            CameraSplineInstruction spline = animation.toBedrock();

            assertEquals(2, spline.getTotalTime());
            assertEquals(org.cloudburstmc.protocol.bedrock.data.camera.CameraSplineType.LINEAR, spline.getType());
            assertEquals(animation.points(), spline.getCurve());
            CameraSplineInstruction.SplineRotationOption rotation = spline.getRotationOption().get(0);
            assertEquals(Vector3f.from(-10, 150, 45), rotation.getKeyFrameValues());
            assertEquals(CameraEase.EASE_OUT_BACK, rotation.getEase());
            assertEquals("", spline.getSplineIdentifier());
            assertFalse(spline.isLoadFromJson());
        });
    }

    @Test
    void invalidValuesThrowWhereTheyAreGiven() {
        GeyserMockContext.mockContext(() -> {
            assertThrows(IllegalArgumentException.class, () -> new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, CameraSplineType.LINEAR, 0));
            assertThrows(IllegalArgumentException.class, () -> new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, CameraSplineType.LINEAR, Float.NaN));

            GeyserCameraAnimation.Builder builder = path(CameraSplineType.LINEAR, 2, 0);
            assertThrows(IllegalArgumentException.class, () -> builder.point(Vector3f.from(0, Float.POSITIVE_INFINITY, 0)));
            assertThrows(IllegalArgumentException.class, () -> builder.progress(1.5f, 1));
            assertThrows(IllegalArgumentException.class, () -> builder.progress(1, 2.5f));
            assertThrows(IllegalArgumentException.class, () -> builder.rotation(0, Float.NaN, 0, 1));

            builder.progress(0.5f, 1);
            assertThrows(IllegalArgumentException.class, () -> builder.progress(0.6f, 0.5f));
            // Same time is a cut, and a pitch past 90 turns the camera over
            builder.progress(0.6f, 1);
            builder.progress(0.7f, 1.5f);
            builder.rotation(0, 0, 0, 1);
            builder.rotation(120, 0, 0, 1);
        });
    }

    @Test
    void builtKeyFramesAreAddedLikeTheShortcuts() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation shortcuts = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 4, 3)
                .progress(0.25f, 1, CameraEaseType.EASE_IN_OUT_SINE)
                .progress(1, 3)
                .rotation(10, 20, 30, 0, CameraEaseType.EASE_OUT_BACK)
                .rotation(0, 90, 0, 3)
                .build();
            GeyserCameraAnimation built = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 4, 3)
                .progress(new GeyserCameraProgressKeyFrame.Builder().progress(0.25f).timeSeconds(1).easeType(CameraEaseType.EASE_IN_OUT_SINE).build())
                .progress(new GeyserCameraProgressKeyFrame.Builder().progress(1).timeSeconds(3).build())
                .rotation(new GeyserCameraRotationKeyFrame.Builder().rotation(10, 20).roll(30).easeType(CameraEaseType.EASE_OUT_BACK).build())
                .rotation(new GeyserCameraRotationKeyFrame.Builder().rotation(0, 90).timeSeconds(3).build())
                .build();

            assertEquals(shortcuts, built);
            assertEquals(shortcuts.toBedrock(), built.toBedrock());
        });
    }

    @Test
    void keyFrameBuildersDefaultToTheStartAndCheckTheirValues() {
        assertEquals(new GeyserCameraProgressKeyFrame(0, 0, CameraEaseType.LINEAR), new GeyserCameraProgressKeyFrame.Builder().build());
        assertEquals(new GeyserCameraRotationKeyFrame(0, 0, 0, 0, CameraEaseType.LINEAR), new GeyserCameraRotationKeyFrame.Builder().build());

        assertThrows(IllegalArgumentException.class, () -> new GeyserCameraProgressKeyFrame.Builder().progress(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> new GeyserCameraProgressKeyFrame.Builder().progress(1.1f));
        assertThrows(IllegalArgumentException.class, () -> new GeyserCameraProgressKeyFrame.Builder().timeSeconds(-1));
        assertThrows(NullPointerException.class, () -> new GeyserCameraProgressKeyFrame.Builder().easeType(null));
        assertThrows(IllegalArgumentException.class, () -> new GeyserCameraRotationKeyFrame.Builder().rotation(Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new GeyserCameraRotationKeyFrame.Builder().roll(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new GeyserCameraRotationKeyFrame.Builder().timeSeconds(Float.NaN));
        assertThrows(NullPointerException.class, () -> new GeyserCameraRotationKeyFrame.Builder().easeType(null));
    }

    @Test
    void keyFrameBuildersAreProvidedToTheApi() {
        Map<Class<?>, ProviderSupplier> providers = new ProviderRegistryLoader().load(new IdentityHashMap<>());
        assertInstanceOf(GeyserCameraProgressKeyFrame.Builder.class, providers.get(CameraProgressKeyFrame.Builder.class).create());
        assertInstanceOf(GeyserCameraRotationKeyFrame.Builder.class, providers.get(CameraRotationKeyFrame.Builder.class).create());
    }

    @Test
    void builtKeyFramesAreCheckedAgainstTheAnimation() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation.Builder builder = path(CameraSplineType.LINEAR, 2, 3);
            assertThrows(IllegalArgumentException.class, () -> builder.progress(new GeyserCameraProgressKeyFrame.Builder().timeSeconds(2.5f).build()));
            assertThrows(IllegalArgumentException.class, () -> builder.rotation(new GeyserCameraRotationKeyFrame.Builder().timeSeconds(2.5f).build()));

            builder.progress(new GeyserCameraProgressKeyFrame.Builder().progress(0.5f).timeSeconds(1).build());
            assertThrows(IllegalArgumentException.class, () -> builder.progress(new GeyserCameraProgressKeyFrame.Builder().timeSeconds(0.5f).build()));
            builder.rotation(new GeyserCameraRotationKeyFrame.Builder().timeSeconds(1).build());
            assertThrows(IllegalArgumentException.class, () -> builder.rotation(new GeyserCameraRotationKeyFrame.Builder().timeSeconds(0.5f).build()));

            assertThrows(NullPointerException.class, () -> builder.progress(null));
            assertThrows(IllegalArgumentException.class, () -> builder.rotation(new CameraRotationKeyFrame() {
                @Override
                public float pitch() {
                    return 0;
                }

                @Override
                public float yaw() {
                    return 0;
                }

                @Override
                public float roll() {
                    return 0;
                }

                @Override
                public float timeSeconds() {
                    return 1.5f;
                }

                @Override
                public CameraEaseType easeType() {
                    return CameraEaseType.LINEAR;
                }
            }));
        });
    }

    @Test
    void shortPathsAndMissingRotationsAreRejected() {
        GeyserMockContext.mockContext(() -> {
            assertThrows(IllegalArgumentException.class, () -> path(CameraSplineType.CATMULL_ROM, 1, 3).rotation(0, 0, 0, 0).build());
            assertThrows(IllegalArgumentException.class, () -> path(CameraSplineType.LINEAR, 1, 2).rotation(0, 0, 0, 0).build());
            assertThrows(IllegalArgumentException.class, () -> path(CameraSplineType.LINEAR, 1, 3).build());
        });
    }

    @Test
    void endPoseLooksTheSameWayUpright() {
        assertEquals(Vector2f.from(45, 5), GeyserCameraData.upright(45, 5));
        assertEquals(Vector2f.from(60, 210), GeyserCameraData.upright(120, 30));
        assertEquals(Vector2f.from(-80, 190), GeyserCameraData.upright(-100, 10));
        assertEquals(Vector2f.from(-90, 5), GeyserCameraData.upright(270, 5));
    }

    @Test
    void theCameraRestsAtTheEndTheProgressFinishesNearerTo() {
        GeyserMockContext.mockContext(() -> {
            GeyserCameraAnimation forward = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 4, 3)
                .rotation(0, 0, 0, 0)
                .build();
            assertEquals(Vector3f.from(2, 64, 0), forward.restingPoint());

            GeyserCameraAnimation back = (GeyserCameraAnimation) path(CameraSplineType.LINEAR, 4, 3)
                .progress(1, 0)
                .progress(0, 4)
                .rotation(0, 0, 0, 0)
                .build();
            assertEquals(Vector3f.from(0, 64, 0), back.restingPoint());
        });
    }
}
