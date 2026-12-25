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
import org.cloudburstmc.protocol.bedrock.data.ControlScheme;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraEase;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraFadeInstruction;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraSetInstruction;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.CameraInstructionPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundControlSchemeSetPacket;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraControlScheme;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraFade;
import org.geysermc.geyser.api.bedrock.camera.CameraPerspective;
import org.geysermc.geyser.api.bedrock.camera.CameraSet;
import org.geysermc.geyser.api.bedrock.camera.CameraSplineType;
import org.geysermc.geyser.api.bedrock.camera.FreeCameraSet;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.ItemFrameEntity;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeyserCameraDataTest {

    private static final Vector3f POSITION = Vector3f.from(1, 70, 2);

    private final List<BedrockPacket> packets = new ArrayList<>();
    private final List<BedrockPacket> sentImmediately = new ArrayList<>();
    private final List<Runnable> scheduled = new ArrayList<>();
    private final List<Runnable> latencyReplies = new ArrayList<>();
    private GeyserSession session;
    private GeyserCameraData camera;

    private void withCamera(Consumer<GeyserCameraData> test) {
        withCamera(List::of, test);
    }

    private void withCamera(Supplier<List<GeyserCameraPreset>> customPresets, Consumer<GeyserCameraData> test) {
        GeyserMockContext.mockContext(context -> {
            session = context.mock(GeyserSession.class);
            doAnswer(invocation -> packets.add(invocation.getArgument(0))).when(session).sendUpstreamPacket(any());
            doAnswer(invocation -> {
                sentImmediately.add(invocation.getArgument(0));
                return packets.add(invocation.getArgument(0));
            }).when(session).sendUpstreamPacketImmediately(any());
            doAnswer(invocation -> {
                scheduled.add(invocation.getArgument(0));
                return null;
            }).when(session).scheduleInEventLoop(any(), anyLong(), any(TimeUnit.class));
            doAnswer(invocation -> latencyReplies.add(invocation.getArgument(2)))
                .when(session).sendNetworkLatencyStackPacket(anyLong(), anyBoolean(), any());
            doAnswer(invocation -> {
                invocation.<Runnable>getArgument(0).run();
                return null;
            }).when(session).ensureInEventLoop(any());

            camera = new GeyserCameraData(session);
            camera.setPresets(CameraPresetRegistry.create(customPresets.get()), Map.of());
            test.accept(camera);
        });
    }

    private static CameraSet free() {
        return freeBuilder().build();
    }

    private static GeyserCameraSet.Free.Builder freeBuilder() {
        return new GeyserCameraSet.Free.Builder(GeyserCameraPreset.FREE).position(POSITION).rotation(10, 90);
    }

    /**
     * {@link #free()} looking at an entity.
     */
    private static CameraSet freeLookingAt(Entity entity) {
        return freeBuilder().lookAt(entity).build();
    }

    private static CameraSet following(GeyserCameraPreset.Follow preset, Entity entity) {
        return new GeyserCameraSet.Follow.Builder(preset).attachTo(entity).build();
    }

    private static CameraFade fade(float holdSeconds) {
        return new GeyserCameraFade.Builder().color(Color.BLACK).fadeHoldSeconds(holdSeconds).build();
    }

    private static GeyserCameraPreset relative() {
        return (GeyserCameraPreset) new GeyserCameraPresetBuilder.Free(Identifier.of("test", "relative"))
            .controlScheme(CameraControlScheme.CAMERA_RELATIVE)
            .build();
    }

    private Entity entity(long geyserId) {
        Entity entity = mock(Entity.class);
        when(entity.getSession()).thenReturn(session);
        when(entity.isValid()).thenReturn(true);
        when(entity.geyserId()).thenReturn(geyserId);
        when(entity.position()).thenReturn(Vector3f.from(geyserId, 64, 0));
        when(entity.getBoundingBoxHeight()).thenReturn(2f);
        return entity;
    }

    private static CameraAnimation animation(GeyserCameraPreset.Free preset) {
        GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(preset, CameraSplineType.LINEAR, 2);
        for (int i = 0; i < 3; i++) {
            builder.point(Vector3f.from(i, 64, 0));
        }
        return builder.rotation(0, 0, 0, 0).build();
    }

    private void endAnimation() {
        camera.animationEndsAt = System.nanoTime() - 1;
        runScheduled();
    }

    private CameraInstructionPacket onlyPacket() {
        assertEquals(1, packets.size(), () -> "Expected one packet, got " + packets);
        return assertInstanceOf(CameraInstructionPacket.class, packets.remove(0));
    }

    private ControlScheme onlyScheme() {
        assertEquals(1, packets.size(), () -> "Expected one packet, got " + packets);
        return assertInstanceOf(ClientboundControlSchemeSetPacket.class, packets.remove(0)).getScheme();
    }

    /**
     * A remove target goes out twice: on its own right away, since the client ignores it in the same batch as a teleport,
     * and queued, so it still comes after camera packets queued before it.
     */
    private void assertRemovesTarget() {
        assertEquals(2, packets.size(), () -> "Expected two packets, got " + packets);
        CameraInstructionPacket now = assertInstanceOf(CameraInstructionPacket.class, packets.get(0));
        CameraInstructionPacket queued = assertInstanceOf(CameraInstructionPacket.class, packets.get(1));
        assertTrue(now.getRemoveTarget().orElse(false));
        assertTrue(queued.getRemoveTarget().orElse(false));
        assertEquals(1, sentImmediately.size());
        assertSame(now, sentImmediately.get(0));
        packets.clear();
        sentImmediately.clear();
    }

    @Test
    void stoppingToLookAtAnEntitySetsTheCameraAgain() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();

            camera.setCamera(free());
            assertRemovesTarget();
            clientApplied();
            assertEquals(Vector2f.from(10, 90), onlyPacket().getSetInstruction().getRot());
            assertNull(camera.lookingAt());
            assertEquals(free(), camera.currentSet());
        });
    }

    @Test
    void anotherEntityToLookAtReplacesTheTarget() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();

            Entity other = entity(6);
            camera.setCamera(freeBuilder().lookAt(other, Vector3f.UP).build());
            assertEquals(Vector3f.UP, onlyPacket().getTargetInstruction().getTargetCenterOffset());

            camera.setCamera(freeLookingAt(other));
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(POSITION, packet.getSetInstruction().getPos());
            assertFalse(packet.getRemoveTarget().isPresent());
            assertEquals(6, packet.getTargetInstruction().getUniqueEntityId());
            assertNull(packet.getTargetInstruction().getTargetCenterOffset(), "The offset is gone");
            assertSame(other, camera.lookingAt());
        });
    }

    @Test
    void anEasedSetFacesThePlayersEyes() {
        withCamera(camera -> {
            Entity player = entity(5);
            when(player.getOffset()).thenReturn(1.5f);
            camera.setCamera(freeBuilder().lookAt(player).ease(CameraEaseType.LINEAR, 2).build());
            assertEquals(Vector3f.from(5, 65.5f, 0), onlyPacket().getSetInstruction().getFacing());
        });
    }

    @Test
    void anEasedSetTurnsTheOffsetWithTheEntity() {
        withCamera(camera -> {
            Entity facingWest = entity(5);
            when(facingWest.getYaw()).thenReturn(90f);
            camera.setCamera(freeBuilder().lookAt(facingWest, Vector3f.from(1, 0, 2)).ease(CameraEaseType.LINEAR, 2).build());
            Vector3f facing = onlyPacket().getSetInstruction().getFacing();
            assertEquals(0, facing.distance(3, 64, 1), 0.001, "1 block to its left, 2 blocks in front");
        });
    }

    @Test
    void whatFollowsARemoveTargetWaitsInItsOrder() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();
            camera.clearCameraInstructions();
            camera.setCamera(freeLookingAt(entity(6)));
            assertRemovesTarget();

            replyToLatency();
            assertTrue(packets.isEmpty(), "Not before the next PlayerAuthInputPacket");
            camera.onPlayerAuthInput();
            assertEquals(2, packets.size());
            CameraInstructionPacket handBack = assertInstanceOf(CameraInstructionPacket.class, packets.remove(0));
            assertEquals("minecraft:first_person", handBack.getSetInstruction().getPreset().getIdentifier());
            assertEquals(6, onlyPacket().getTargetInstruction().getUniqueEntityId());

            camera.setCamera(freeLookingAt(entity(7)));
            assertEquals(7, onlyPacket().getTargetInstruction().getUniqueEntityId(), "Nothing to wait for any more");
        });
    }

    @Test
    void aSecondRemoveTargetIsWaitedForAsWell() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            camera.setCamera(free());
            camera.setCamera(freeLookingAt(entity(6)));
            camera.setCamera(free());
            packets.clear();
            sentImmediately.clear();

            clientApplied();
            assertNull(((CameraInstructionPacket) packets.remove(0)).getTargetInstruction());
            assertEquals(6, ((CameraInstructionPacket) packets.remove(0)).getTargetInstruction().getUniqueEntityId());
            assertRemovesTarget();
            clientApplied();
            assertNotNull(onlyPacket().getSetInstruction());
        });
    }

    @Test
    void whatWaitsIsSentWithoutInputFromADeadPlayer() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();
            camera.setCamera(free());
            assertRemovesTarget();

            replyToLatency();
            assertTrue(packets.isEmpty());
            runScheduled();
            assertNotNull(onlyPacket().getSetInstruction());
            camera.onPlayerAuthInput();
            assertTrue(packets.isEmpty(), "Not a second time");
        });
    }

    @Test
    void anAnimationWaitsUntilTheClientRemovedTheTarget() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();

            CompletableFuture<Boolean> finished = camera.playAnimation(animation(GeyserCameraPreset.FREE));
            assertRemovesTarget();
            assertTrue(camera.isAnimationPlaying());
            assertTrue(scheduled.isEmpty(), "Its time starts with it");

            clientApplied();
            assertNotNull(onlyPacket().getSplineInstruction());
            endAnimation();
            assertTrue(finished.join());
        });
    }

    @Test
    void anotherEntityToFollowReplacesTheAttach() {
        withCamera(camera -> {
            camera.setCamera(following(GeyserCameraPreset.FOLLOW_ORBIT, entity(5)));
            packets.clear();

            camera.setCamera(following(GeyserCameraPreset.FOLLOW_ORBIT, entity(6)));
            CameraInstructionPacket packet = onlyPacket();
            assertNotNull(packet.getSetInstruction());
            assertFalse(packet.getDetachFromEntity().isPresent());
            assertEquals(6, packet.getAttachInstruction().getUniqueEntityId());

            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            packet = onlyPacket();
            assertNotNull(packet.getSetInstruction(), "Following the player again sets the camera again");
            assertTrue(packet.getDetachFromEntity().orElse(false));
            assertNull(camera.attachedEntity());
        });
    }

    @Test
    void lookAtAndAttachToChangeTheCurrentSet() {
        withCamera(camera -> {
            assertThrows(IllegalStateException.class, () -> camera.lookAt(entity(5)), "No set yet");

            camera.setCamera(free());
            packets.clear();
            camera.lookAt(entity(5));
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(POSITION, packet.getSetInstruction().getPos());
            assertEquals(5, packet.getTargetInstruction().getUniqueEntityId());

            camera.lookAt(null);
            assertRemovesTarget();
            clientApplied();
            assertNotNull(onlyPacket().getSetInstruction(), "Not looking at it any more sets the camera again");
            assertNull(camera.lookingAt());

            camera.lookAt(null);
            assertTrue(packets.isEmpty(), "Nothing changed");
            assertThrows(IllegalStateException.class, () -> camera.attachTo(entity(5)), "A free set cannot follow");

            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            packets.clear();
            camera.attachTo(entity(6));
            packet = onlyPacket();
            assertNotNull(packet.getSetInstruction());
            assertEquals(6, packet.getAttachInstruction().getUniqueEntityId());
        });
    }

    @Test
    void lookAtLeavesTheEaseOut() {
        withCamera(camera -> {
            camera.setCamera(freeBuilder().ease(CameraEaseType.LINEAR, 2).build());
            packets.clear();
            camera.lookAt(entity(5));
            CameraInstructionPacket packet = onlyPacket();
            assertNull(packet.getSetInstruction().getEase());
            assertEquals(5, packet.getTargetInstruction().getUniqueEntityId());
        });
    }

    @Test
    void aSetForAnotherEntityBringsItsFieldOfView() {
        withCamera(camera -> {
            camera.setCamera(freeBuilder().lookAt(entity(5)).fov(40).build());
            camera.setFov(100f);
            packets.clear();

            camera.setCamera(freeBuilder().lookAt(entity(6)).fov(40).build());
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(6, packet.getTargetInstruction().getUniqueEntityId());
            assertEquals(40f, packet.getFovInstruction().getFov());
            assertEquals(40f, camera.fov());
        });
    }

    @Test
    void anEasedSetForAnotherEntityStillMoves() {
        withCamera(camera -> {
            camera.setCamera(freeBuilder().ease(CameraEaseType.LINEAR, 2).lookAt(entity(5)).build());
            clientApplied();
            packets.clear();

            camera.setCamera(freeBuilder().ease(CameraEaseType.LINEAR, 2).lookAt(entity(6)).build());
            assertRemovesTarget();
            clientApplied();
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(POSITION, packet.getSetInstruction().getPos());
            assertNotNull(packet.getSetInstruction().getEase());
            assertNull(packet.getTargetInstruction(), "The client does not ease with a target");
        });
    }

    @Test
    void lookAtKeepsTheFieldOfViewSetSince() {
        withCamera(camera -> {
            camera.setCamera(freeBuilder().fov(40).build());
            camera.setFov(100f);
            packets.clear();

            camera.lookAt(entity(5));
            CameraInstructionPacket packet = onlyPacket();
            assertNull(packet.getFovInstruction(), "An ease of it goes on");
            assertEquals(100f, camera.fov());
        });
    }

    @Test
    void aSetDifferingInMoreThanTheEntityIsSentInFull() {
        withCamera(camera -> {
            Entity target = entity(5);
            camera.setCamera(free());
            packets.clear();

            camera.setCamera(freeBuilder().position(Vector3f.from(5, 70, 5)).lookAt(target).build());
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(Vector3f.from(5, 70, 5), packet.getSetInstruction().getPos());
            assertEquals(5, packet.getTargetInstruction().getUniqueEntityId());

            camera.setCamera(freeBuilder().lookAt(entity(6)).fade(fade(1)).build());
            packet = onlyPacket();
            assertNotNull(packet.getSetInstruction(), "A fade comes with a set");
            assertNotNull(packet.getFadeInstruction());

            CameraSet same = freeLookingAt(target);
            camera.setCamera(same);
            packets.clear();
            camera.setCamera(same);
            packet = onlyPacket();
            assertNotNull(packet.getSetInstruction(), "The same set again is sent in full");
            assertEquals(5, packet.getTargetInstruction().getUniqueEntityId());
        });
    }

    @Test
    void anAnimationOrAClearEndsTheSetCompared() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, CameraSplineType.LINEAR, 5);
            for (int i = 0; i < 3; i++) {
                builder.point(Vector3f.from(i, 64, 0));
            }
            camera.playAnimation(builder.rotation(0, 0, 0, 0).build());
            assertNull(camera.currentSet());
            clientApplied();
            packets.clear();

            camera.setCamera(freeLookingAt(entity(6)));
            assertNotNull(onlyPacket().getSetInstruction(), "The animation moved the camera");

            camera.clearCameraInstructions();
            assertNull(camera.currentSet());
            clientApplied();
            packets.clear();
            sentImmediately.clear();
            camera.setCamera(freeLookingAt(entity(7)));
            assertNotNull(onlyPacket().getSetInstruction(), "The clear dropped the camera");
        });
    }

    @Test
    void anEasedSetLooksAtItsEntityOnceTheClientSwitched() {
        withCamera(camera -> {
            camera.setCamera(freeBuilder().lookAt(entity(5)).ease(CameraEaseType.LINEAR, 2).build());
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(2f, packet.getSetInstruction().getEase().getTime());
            assertNull(packet.getTargetInstruction(), "Not with the eased set");
            assertEquals(Vector3f.from(5, 64, 0), packet.getSetInstruction().getFacing(), "Faces the entity until then");
            assertNull(packet.getSetInstruction().getRot());
            replyToLatency();
            camera.onPlayerAuthInput();
            assertEquals(5, onlyPacket().getTargetInstruction().getUniqueEntityId());
        });
    }

    @Test
    void easedSetsBeforeTheClientSwitchedFaceTheirEntity() {
        withCamera(camera -> {
            Entity target = entity(5);
            for (int x = 1; x <= 3; x++) {
                camera.setCamera(freeBuilder().position(Vector3f.from(x, 70, 0)).lookAt(target, Vector3f.UP).ease(CameraEaseType.LINEAR, 0.05f).build());
                CameraInstructionPacket packet = (CameraInstructionPacket) packets.get(packets.size() - 1);
                assertEquals(Vector3f.from(5, 65, 0), packet.getSetInstruction().getFacing());
                clientApplied();
            }
            assertEquals(3, packets.size(), "No target in between that would have to be removed again");
            packets.clear();

            runScheduled();
            clientApplied();
            assertEquals(5, onlyPacket().getTargetInstruction().getUniqueEntityId(), "Only the last set gets its target");
        });
    }

    @Test
    void anEasedSetFacesAPassengerWhereItsVehicleIs() {
        withCamera(camera -> {
            Entity vehicle = entity(6);
            Entity passenger = entity(5);
            when(vehicle.getEntityType()).thenReturn(EntityType.PIG);
            when(passenger.getEntityType()).thenReturn(EntityType.PIG);
            when(passenger.getVehicle()).thenReturn(vehicle);
            camera.setCamera(freeBuilder().lookAt(passenger).ease(CameraEaseType.LINEAR, 2).build());
            assertEquals(Vector3f.from(6, 65.5f, 0), onlyPacket().getSetInstruction().getFacing());
        });
    }

    @Test
    void anEasedSetDropsTheTarget() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();
            sentImmediately.clear();
            camera.setCamera(freeBuilder().ease(CameraEaseType.LINEAR, 2).build());
            assertRemovesTarget();
            clientApplied();
            assertEquals(2f, onlyPacket().getSetInstruction().getEase().getTime(), "The client does not ease with a target");
        });
    }

    /**
     * The client answers that it applied everything sent so far.
     */
    private void clientApplied() {
        replyToLatency();
        camera.onPlayerAuthInput();
    }

    private void replyToLatency() {
        List<Runnable> replies = List.copyOf(latencyReplies);
        latencyReplies.clear();
        replies.forEach(Runnable::run);
    }

    private void runScheduled() {
        List<Runnable> tasks = List.copyOf(scheduled);
        scheduled.clear();
        tasks.forEach(Runnable::run);
    }

    @Test
    void aCameraWhileSpectatingReplacesTheSpectatorViewWithItsEase() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            assertTrue(camera.isSpectatorViewActive());
            camera.setCamera(new GeyserCameraSet.Free.Builder(GeyserCameraPreset.FREE)
                .position(POSITION).rotation(10, 90).ease(CameraEaseType.EASE_IN_OUT_SINE, 2).fov(80, CameraEaseType.LINEAR, 1)
                .build());
            CameraInstructionPacket packet = onlyPacket();
            CameraSetInstruction set = packet.getSetInstruction();
            assertEquals("minecraft:free", set.getPreset().getIdentifier());
            assertEquals(POSITION, set.getPos());
            assertEquals(2f, set.getEase().getTime());
            assertEquals(80f, packet.getFovInstruction().getFov());
            assertFalse(camera.isSpectatorViewActive());

            camera.setFov(70f);
            assertEquals(70f, onlyPacket().getFovInstruction().getFov());
        });
    }

    @Test
    void spectatingEndingAfterACameraWasSwitchedToSendsNothing() {
        withCamera(camera -> {
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            camera.onSpectatingStarted();
            camera.setCamera(free());
            packets.clear();

            camera.onSpectatingStopped();
            assertTrue(packets.isEmpty(), "The client already shows that camera");
            assertTrue(scheduled.isEmpty());
            assertEquals(GeyserCameraPreset.FREE.identifier(), camera.currentPreset().identifier());
        });
    }

    @Test
    void everySwitchWhileSpectatingIsSentInFull() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            camera.onSpectatingStarted();
            packets.clear();
            camera.setCamera(freeLookingAt(entity(6)));
            CameraInstructionPacket packet = onlyPacket();
            assertNotNull(packet.getSetInstruction(), "The client shows the spectator view, not the current set");
            assertEquals(6, packet.getTargetInstruction().getUniqueEntityId());
        });
        withCamera(camera -> {
            camera.forceCameraPerspective(CameraPerspective.THIRD_PERSON);
            camera.onSpectatingStarted();
            packets.clear();
            camera.forceCameraPerspective(CameraPerspective.THIRD_PERSON);
            assertEquals("minecraft:third_person", onlyPacket().getSetInstruction().getPreset().getIdentifier());
        });
    }

    @Test
    void aClearAfterACameraWhileSpectatingGivesTheSpectatorViewBack() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.setCamera(free());
            packets.clear();

            camera.clearCameraInstructions();
            assertTrue(packets.isEmpty(), "The spectator view takes over with its next tick");
            assertTrue(camera.isSpectatorViewActive());

            camera.onSpectatingStopped();
            assertEquals("minecraft:first_person", onlyPacket().getSetInstruction().getPreset().getIdentifier());
        });
    }

    @Test
    void theCameraFromBeforeSpectatingComesBack() {
        withCamera(camera -> {
            camera.setCamera(free());
            packets.clear();

            camera.onSpectatingStarted();
            assertTrue(packets.isEmpty());
            camera.onSpectatingStopped();

            CameraInstructionPacket packet = onlyPacket();
            assertEquals("minecraft:free", packet.getSetInstruction().getPreset().getIdentifier());
            assertEquals(POSITION, packet.getSetInstruction().getPos(), "An animation may have moved it since");
            assertNull(packet.getFovInstruction(), "The field of view did not change");
        });
    }

    @Test
    void theTargetComesBackAfterSpectating() {
        withCamera(camera -> {
            Entity target = entity(5);
            camera.setCamera(freeLookingAt(target));
            packets.clear();

            // The first spectator view packet removes the target from the camera it leaves
            camera.onSpectatingStarted();
            assertTrue(packets.isEmpty());

            camera.onSpectatingStopped();
            assertEquals(5, onlyPacket().getTargetInstruction().getUniqueEntityId());
        });
    }

    @Test
    void withoutACameraThePlayersOwnComesBack() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.onSpectatingStopped();

            CameraSetInstruction set = onlyPacket().getSetInstruction();
            assertEquals("minecraft:first_person", set.getPreset().getIdentifier());
            assertTrue(set.getDefaultPreset().orElse(false));

            runScheduled();
            assertTrue(onlyPacket().getClear().orElse(false));
        });
    }

    @Test
    void aCameraRightAfterSpectatingIsNotCleared() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.onSpectatingStopped();
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            packets.clear();

            runScheduled();
            assertTrue(packets.isEmpty());
        });
    }

    @Test
    void aClearWhileSpectatingGivesThePlayerCameraBack() {
        withCamera(camera -> {
            camera.setCamera(free());
            packets.clear();
            camera.onSpectatingStarted();
            camera.clearCameraInstructions();
            assertTrue(packets.isEmpty());

            camera.onSpectatingStopped();
            assertEquals("minecraft:first_person", onlyPacket().getSetInstruction().getPreset().getIdentifier());
            assertNull(camera.currentPreset());
        });
    }

    @Test
    void aClearHandsTheCameraBackBeforeItClears() {
        withCamera(camera -> {
            camera.setCamera(new GeyserCameraSet.Free.Builder(GeyserCameraPreset.FREE).position(POSITION).lookAt(entity(5)).fov(80).build());
            packets.clear();

            // A clear right after a set would leave the client on that set
            camera.clearCameraInstructions();
            assertRemovesTarget();
            clientApplied();
            CameraInstructionPacket handBack = onlyPacket();
            assertEquals("minecraft:first_person", handBack.getSetInstruction().getPreset().getIdentifier());
            assertTrue(handBack.getSetInstruction().getDefaultPreset().orElse(false));
            assertFalse(handBack.getClear().orElse(false));
            // The clear that resets these two is not sent if another camera is asked for first
            assertTrue(handBack.getFovInstruction().isClear());
            assertNull(camera.currentPreset());
            assertNull(camera.lookingAt());
            assertNull(camera.fov());

            runScheduled();
            assertTrue(onlyPacket().getClear().orElse(false));
        });
    }

    @Test
    void aCameraRightAfterAClearIsNotCleared() {
        withCamera(camera -> {
            camera.setCamera(free());
            camera.clearCameraInstructions();
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            packets.clear();

            runScheduled();
            assertTrue(packets.isEmpty());
        });
    }

    @Test
    void aFieldOfViewAskedForAfterAClearOutlivesIt() {
        withCamera(camera -> {
            camera.setCamera(free());
            camera.clearCameraInstructions();
            camera.setFov(70f);
            packets.clear();

            runScheduled();
            assertEquals(2, packets.size());
            assertTrue(((CameraInstructionPacket) packets.get(0)).getClear().orElse(false));
            assertEquals(70f, ((CameraInstructionPacket) packets.get(1)).getFovInstruction().getFov());
        });
    }

    @Test
    void aClearWithoutACameraIsSentAtOnce() {
        withCamera(camera -> {
            camera.setFov(80f);
            packets.clear();

            camera.clearCameraInstructions();
            assertTrue(onlyPacket().getClear().orElse(false));
            assertTrue(scheduled.isEmpty());
        });
    }

    @Test
    void anAnimationPausesTheSpectatorView() {
        withCamera(camera -> {
            GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, CameraSplineType.CATMULL_ROM, 2);
            for (int i = 0; i < 4; i++) {
                builder.point(Vector3f.from(i, 64, 0));
            }
            GeyserCameraAnimation animation = (GeyserCameraAnimation) builder.rotation(10, 20, 30, 0).build();
            camera.onSpectatingStarted();
            camera.playAnimation(animation);
            assertNotNull(onlyPacket().getSplineInstruction());
            assertFalse(camera.isSpectatorViewActive());

            camera.animationEndsAt = System.nanoTime() - 1;
            assertTrue(camera.isSpectatorViewActive(), "The spectator view comes back once the animation ran out");
        });
    }

    @Test
    void theCameraFromBeforeSpectatingComesBackAfterAnAnimation() {
        withCamera(camera -> {
            Entity target = entity(5);
            CameraSet before = freeLookingAt(target);
            camera.setCamera(before);
            camera.onSpectatingStarted();
            camera.playAnimation(animation(GeyserCameraPreset.FREE));
            assertNull(camera.currentSet());
            clientApplied();
            packets.clear();

            endAnimation();
            assertTrue(packets.isEmpty(), "The spectator view takes over with its next tick");
            assertEquals(before, camera.currentSet());
            assertSame(target, camera.lookingAt());

            camera.onSpectatingStopped();
            CameraInstructionPacket packet = onlyPacket();
            assertEquals(POSITION, packet.getSetInstruction().getPos(), "The animation moved the camera");
            assertEquals(5, packet.getTargetInstruction().getUniqueEntityId());
        });
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.playAnimation(animation(GeyserCameraPreset.FREE));
            endAnimation();
            packets.clear();
            camera.onSpectatingStopped();
            assertEquals("minecraft:first_person", onlyPacket().getSetInstruction().getPreset().getIdentifier());
        });
    }

    @Test
    void anAnimationOutlivingTheSpectatorViewRunsOutFirst() {
        withCamera(camera -> {
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            camera.onSpectatingStarted();
            camera.playAnimation(animation(GeyserCameraPreset.FREE));
            packets.clear();

            camera.onSpectatingStopped();
            assertTrue(packets.isEmpty(), "The animation is still showing");
            endAnimation();
            assertEquals("minecraft:follow_orbit", onlyPacket().getSetInstruction().getPreset().getIdentifier());
        });
    }

    @Test
    void aCameraSwitchedToDuringAnAnimationWhileSpectatingStays() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.playAnimation(animation(GeyserCameraPreset.FREE));
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            packets.clear();

            endAnimation();
            camera.onSpectatingStopped();
            assertTrue(packets.isEmpty());
            assertEquals(GeyserCameraPreset.FOLLOW_ORBIT.identifier(), camera.currentPreset().identifier());
        });
        withCamera(camera -> {
            camera.setCamera(free());
            camera.onSpectatingStarted();
            camera.playAnimation(animation(GeyserCameraPreset.FREE));
            camera.clearCameraInstructions();
            endAnimation();
            assertNull(camera.currentPreset(), "Cleared since");
        });
    }

    @Test
    void aDimensionChangeSendsAFreeCameraBackToThePlayer() {
        withCamera(camera -> {
            camera.setCamera(free());
            camera.setFov(80f);
            packets.clear();

            camera.onDimensionChange();
            assertEquals(2, packets.size());
            assertTrue(((CameraInstructionPacket) packets.get(0)).getClear().orElse(false));
            assertEquals(80f, ((CameraInstructionPacket) packets.get(1)).getFovInstruction().getFov());
            assertNull(camera.currentPreset());
            assertEquals(80f, camera.fov());
        });
    }

    @Test
    void aDimensionChangeGivesThePlayerTheirOwnControlScheme() {
        withCamera(() -> List.of(relative()), camera -> {
            camera.setCamera(relative());
            packets.clear();

            camera.onDimensionChange();
            assertEquals(2, packets.size(), () -> "Expected two packets, got " + packets);
            assertTrue(((CameraInstructionPacket) packets.get(0)).getClear().orElse(false));
            ClientboundControlSchemeSetPacket scheme = assertInstanceOf(ClientboundControlSchemeSetPacket.class, packets.get(1));
            assertEquals(ControlScheme.LOCKED_PLAYER_RELATIVE_STRAFE, scheme.getScheme());
        });
    }

    @Test
    void aDimensionChangeDropsTheTarget() {
        withCamera(camera -> {
            // The player's own entity, which is not removed with the others
            camera.setCamera(freeLookingAt(entity(1)));
            camera.onDimensionChange();
            assertNull(camera.lookingAt());
            packets.clear();

            camera.setCamera(free());
            assertNull(onlyPacket().getTargetInstruction(), "The clear removed the target on the client");
        });
    }

    @Test
    void anEntityRemovedWhileSpectatedIsNotLookedAtAfterwards() {
        withCamera(camera -> {
            Entity target = entity(5);
            camera.setCamera(freeLookingAt(target));
            packets.clear();
            camera.onSpectatingStarted();

            // EntityCache does this before spectating stops
            camera.onEntityRemoved(target);
            assertTrue(packets.isEmpty());
            camera.onSpectatingStopped();
            CameraInstructionPacket packet = onlyPacket();
            assertEquals("minecraft:free", packet.getSetInstruction().getPreset().getIdentifier());
            assertNull(packet.getTargetInstruction());
            assertNull(camera.lookingAt());
        });
    }

    @Test
    void aRemovedEntityIsNoLongerFollowedOrLookedAt() {
        withCamera(camera -> {
            Entity followed = entity(5);
            camera.setCamera(following(GeyserCameraPreset.FOLLOW_ORBIT, followed));
            packets.clear();

            camera.onEntityRemoved(entity(6));
            assertTrue(packets.isEmpty(), "The camera does not use that entity");
            camera.onEntityRemoved(followed);
            assertTrue(onlyPacket().getDetachFromEntity().orElse(false));
            assertNull(camera.attachedEntity());

            Entity target = entity(7);
            camera.setCamera(freeLookingAt(target));
            packets.clear();
            camera.onEntityRemoved(target);
            assertRemovesTarget();
            assertNull(camera.lookingAt());
        });
    }

    @Test
    void aFieldOfViewWhileSpectatingIsSentAtOnce() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.setFov(80f);
            assertEquals(80f, onlyPacket().getFovInstruction().getFov());
            assertTrue(camera.isSpectatorViewActive(), "The field of view does not replace the spectator view");

            camera.onSpectatingStopped();
            CameraInstructionPacket packet = onlyPacket();
            assertEquals("minecraft:first_person", packet.getSetInstruction().getPreset().getIdentifier());
            assertNull(packet.getFovInstruction());
        });
    }

    @Test
    void aDimensionChangeKeepsOtherCameras() {
        withCamera(camera -> {
            GeyserCameraPreset orbit = GeyserCameraPreset.FOLLOW_ORBIT;
            camera.setCamera(orbit);
            packets.clear();

            camera.onDimensionChange();
            assertTrue(packets.isEmpty());
            assertEquals(orbit.identifier(), camera.currentPreset().identifier());
        });
    }

    @Test
    void aServerSwitchGivesThePlayerTheirCameraBack() {
        withCamera(camera -> {
            camera.onServerSwitch();
            assertTrue(packets.isEmpty(), "Nothing was changed");

            camera.setCamera(free());
            camera.setFov(80f);
            packets.clear();
            camera.onServerSwitch();
            assertEquals("minecraft:first_person", onlyPacket().getSetInstruction().getPreset().getIdentifier());
            assertNull(camera.currentPreset());
            assertNull(camera.fov());
            runScheduled();
            assertTrue(onlyPacket().getClear().orElse(false));
        });
    }

    @Test
    void aDetachWaitsUntilTheClientSwitched() {
        withCamera(camera -> {
            camera.setCamera(following(GeyserCameraPreset.FOLLOW_ORBIT, entity(5)));
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            assertTrue(latencyReplies.isEmpty(), "The same preset again has nothing left on it");

            // An attach binds to every orbit and boom preset, so this one has to be freed once it is active
            camera.setCamera(GeyserCameraPreset.FIXED_BOOM);
            camera.setCamera(GeyserCameraPreset.FIXED_BOOM);
            assertEquals(1, latencyReplies.size(), "Sets of the preset shown do not wait again");
            packets.clear();

            camera.onPlayerAuthInput();
            assertTrue(packets.isEmpty(), "Not before the latency reply");
            replyToLatency();
            assertTrue(packets.isEmpty(), "Not before the next PlayerAuthInputPacket");
            camera.onPlayerAuthInput();
            assertTrue(onlyPacket().getDetachFromEntity().orElse(false));
            camera.onPlayerAuthInput();
            assertTrue(packets.isEmpty());
        });
    }

    @Test
    void aTargetLeftOnAnotherFreePresetIsRemovedOnceItIsActive() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            camera.sendCameraPosition(new GeyserCameraPosition.Builder().position(POSITION).playerPositionForAudio(true).build());
            clientApplied();
            assertEquals(1, latencyReplies.size());
            packets.clear();
            sentImmediately.clear();

            replyToLatency();
            camera.onPlayerAuthInput();
            assertRemovesTarget();
        });
    }

    @Test
    void aDelayedDetachOnlyReachesThePresetItWasMeantFor() {
        withCamera(camera -> {
            camera.setCamera(following(GeyserCameraPreset.FOLLOW_ORBIT, entity(5)));
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);

            camera.setCamera(GeyserCameraPreset.FIXED_BOOM);
            camera.setCamera(free());
            packets.clear();
            replyToLatency();
            camera.onPlayerAuthInput();
            assertTrue(packets.isEmpty(), "The boom preset is no longer active");

            camera.setCamera(GeyserCameraPreset.FIXED_BOOM);
            camera.setCamera(following(GeyserCameraPreset.FIXED_BOOM, entity(6)));
            packets.clear();
            replyToLatency();
            camera.onPlayerAuthInput();
            assertTrue(packets.isEmpty(), "The camera follows an entity again");
        });
    }

    @Test
    void aPresetHasToBeTheOneRegisteredUnderItsIdentifier() {
        withCamera(() -> List.of(relative()), camera -> {
            assertThrows(IllegalArgumentException.class, () -> camera.setCamera(
                new GeyserCameraPresetBuilder.Free(Identifier.of("test", "relative")).build()));
            assertThrows(IllegalArgumentException.class, () -> camera.setCamera(
                new GeyserCameraPresetBuilder.Free(Identifier.of("test", "missing")).build()));
            assertTrue(packets.isEmpty());
            assertNull(camera.currentPreset());

            camera.setCamera(relative());
            assertEquals(Identifier.of("test", "relative"), camera.currentPreset().identifier());
        });
    }

    @Test
    void entitiesOfAnotherSessionOrNoLongerSpawnedAreRejected() {
        withCamera(camera -> {
            camera.setCamera(free());
            Entity foreign = mock(Entity.class);
            when(foreign.getSession()).thenReturn(mock(GeyserSession.class));
            when(foreign.isValid()).thenReturn(true);
            Entity gone = entity(7);
            when(gone.isValid()).thenReturn(false);

            assertThrows(IllegalArgumentException.class, () -> camera.setCamera(freeLookingAt(foreign)));
            assertThrows(IllegalArgumentException.class, () -> camera.setCamera(freeLookingAt(gone)));
            assertNull(camera.lookingAt());
        });
    }

    @Test
    void aSecondAnimationCannotStartWhileOneIsPlaying() {
        withCamera(camera -> {
            GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, CameraSplineType.LINEAR, 5);
            for (int i = 0; i < 3; i++) {
                builder.point(Vector3f.from(i, 64, 0));
            }
            GeyserCameraAnimation animation = (GeyserCameraAnimation) builder.rotation(0, 0, 0, 0).build();

            CompletableFuture<Boolean> first = camera.playAnimation(animation);
            assertTrue(camera.isAnimationPlaying());
            packets.clear();
            assertFalse(camera.playAnimation(animation).join());
            assertTrue(packets.isEmpty());

            assertFalse(first.isDone());
            scheduled.forEach(Runnable::run);
            assertTrue(first.join(), "Completes once the animation's time has run out");
        });
    }

    @Test
    void aControlSchemeAskedForReplacesThePresetsOwnUntilItIsDropped() {
        withCamera(() -> List.of(relative()), camera -> {
            camera.setControlScheme(CameraControlScheme.PLAYER_RELATIVE);
            assertEquals(ControlScheme.PLAYER_RELATIVE, onlyScheme());

            camera.setCamera(relative());
            onlyPacket();
            assertEquals(CameraControlScheme.PLAYER_RELATIVE, camera.controlScheme());

            camera.setControlScheme(null);
            assertEquals(ControlScheme.CAMERA_RELATIVE, onlyScheme(), "The preset's own scheme comes back");
            camera.setControlScheme(null);
            assertTrue(packets.isEmpty(), "The client already uses that scheme");
        });
    }

    /**
     * Queues what the camera hands to the event loop, as when it is called from another thread.
     */
    private List<Runnable> queueEventLoop() {
        List<Runnable> queued = new ArrayList<>();
        doAnswer(invocation -> queued.add(invocation.getArgument(0))).when(session).ensureInEventLoop(any());
        return queued;
    }

    private static void runAll(List<Runnable> queued) {
        while (!queued.isEmpty()) {
            queued.remove(0).run();
        }
    }

    @Test
    void aForcedPerspectiveIsComparedWithTheSwitchesBeforeIt() {
        withCamera(camera -> {
            camera.forceCameraPerspective(CameraPerspective.FIRST_PERSON);
            List<Runnable> queued = queueEventLoop();
            camera.setCamera(free());
            camera.forceCameraPerspective(CameraPerspective.FIRST_PERSON);
            runAll(queued);
            assertEquals(GeyserCameraPreset.FIRST_PERSON.identifier(), camera.currentPreset().identifier());
        });
    }

    @Test
    void anEntityRespawnedOnTheClientIsBoundAgain() {
        withCamera(camera -> {
            Entity hook = entity(5);
            Entity other = entity(6);
            camera.setCamera(freeLookingAt(hook));
            packets.clear();

            camera.onEntityRespawned(other);
            assertTrue(packets.isEmpty(), "The camera does not look at that entity");

            // A respawn can come with a new Bedrock id
            when(hook.geyserId()).thenReturn(9L);
            camera.onEntityRespawned(hook);
            assertEquals(9, onlyPacket().getTargetInstruction().getUniqueEntityId());
        });
    }

    @Test
    void aRegisteredAnimationIsPlayedByItsIdentifier() {
        withCamera(camera -> {
            GeyserCameraAnimation.Builder builder = new GeyserCameraAnimation.Builder(GeyserCameraPreset.FREE, CameraSplineType.LINEAR, 5);
            for (int i = 0; i < 3; i++) {
                builder.point(Vector3f.from(i, 64, 0));
            }
            GeyserCameraAnimation animation = (GeyserCameraAnimation) builder.rotation(0, 0, 0, 0).build();
            Identifier flight = Identifier.of("test", "flight");
            camera.setPresets(CameraPresetRegistry.create(List.of()), Map.of(flight, animation));

            camera.playAnimation(flight);
            assertEquals(animation.toBedrock(), onlyPacket().getSplineInstruction());
            assertThrows(IllegalArgumentException.class, () -> camera.playAnimation(Identifier.of("test", "missing")));
        });
    }
    @Test
    void aFadeCountsAsShowingThroughAClear() {
        withCamera(camera -> {
            assertFalse(camera.isFading());
            camera.sendCameraFade(fade(10));
            assertTrue(camera.isFading());
            camera.clearCameraInstructions();
            assertTrue(camera.isFading());
        });
    }

    @Test
    void aSetsFadeWhileSpectatingIsSentAtOnce() {
        withCamera(camera -> {
            camera.onSpectatingStarted();
            camera.setCamera(new GeyserCameraSet.Free.Builder(GeyserCameraPreset.FREE).position(POSITION).fade(fade(10)).build());
            assertNotNull(onlyPacket().getFadeInstruction());
            assertTrue(camera.isFading());
        });
    }

    @Test
    void aPresetGetsItsOwnOffsetsBackAfterASetReplacedThem() {
        withCamera(camera -> {
            camera.setCamera(new GeyserCameraSet.Follow.Builder(GeyserCameraPreset.FOLLOW_ORBIT).viewOffset(Vector2f.from(2, 0)).build());
            packets.clear();

            // The client keeps the offset for the preset, so the preset's own has to be sent
            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            CameraSetInstruction set = onlyPacket().getSetInstruction();
            assertEquals(Vector2f.ZERO, set.getViewOffset());
            assertEquals(Vector3f.ZERO, set.getEntityOffset());

            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            assertNull(onlyPacket().getSetInstruction().getViewOffset(), "Nothing is left to put back");
        });
    }

    @Test
    void forcingAPerspectiveSwitchesToItsPreset() {
        withCamera(camera -> {
            camera.forceCameraPerspective(CameraPerspective.THIRD_PERSON);
            CameraSetInstruction set = onlyPacket().getSetInstruction();
            assertEquals("minecraft:third_person", set.getPreset().getIdentifier());
            assertNull(set.getPos());
            assertNull(set.getRot());
            assertEquals(CameraPerspective.THIRD_PERSON, camera.forcedCameraPerspective());
            assertEquals(GeyserCameraPreset.THIRD_PERSON.identifier(), camera.currentPreset().identifier());

            camera.forceCameraPerspective(CameraPerspective.THIRD_PERSON);
            assertTrue(packets.isEmpty(), "The perspective is already forced");

            assertThrows(IllegalArgumentException.class, () -> camera.forceCameraPerspective(CameraPerspective.FREE));

            camera.clearCameraInstructions();
            assertNull(camera.forcedCameraPerspective());
        });
    }

    @Test
    void theForcedPerspectiveFollowsThePresetSwitchedTo() {
        withCamera(camera -> {
            camera.setCamera(GeyserCameraPreset.THIRD_PERSON_FRONT);
            assertEquals(CameraPerspective.THIRD_PERSON_FRONT, camera.forcedCameraPerspective());

            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            assertNull(camera.forcedCameraPerspective(), "No perspective stands for an orbit camera");
        });
    }

    @Test
    void aCameraPositionIsSentAsASet() {
        withCamera(camera -> {
            camera.sendCameraPosition(new GeyserCameraPosition.Builder()
                .position(POSITION).rotationX(10).rotationY(90)
                .easeType(CameraEaseType.EASE_IN_OUT_SINE).easeSeconds(2)
                .cameraFade(new GeyserCameraFade.Builder().color(Color.BLACK).fadeInSeconds(1).fadeHoldSeconds(2).fadeOutSeconds(3).build())
                .playerPositionForAudio(true)
                .build());

            CameraInstructionPacket packet = onlyPacket();
            CameraSetInstruction set = packet.getSetInstruction();
            assertEquals("geyser:free_audio", set.getPreset().getIdentifier());
            assertEquals(POSITION, set.getPos());
            assertEquals(Vector2f.from(10, 90), set.getRot());
            assertNull(set.getFacing());
            assertEquals(CameraEase.fromName(CameraEaseType.EASE_IN_OUT_SINE.id()), set.getEase().getEaseType());
            assertEquals(2f, set.getEase().getTime());
            assertEquals(Color.BLACK, packet.getFadeInstruction().getColor());
            assertEquals(new CameraFadeInstruction.TimeData(1, 2, 3), packet.getFadeInstruction().getTimeData());
            assertEquals(CameraPerspective.FREE, camera.forcedCameraPerspective());
            assertEquals(Identifier.of("geyser", "free_audio"), camera.currentPreset().identifier());

            camera.setCamera(camera.currentSet());
            assertEquals("geyser:free_audio", onlyPacket().getSetInstruction().getPreset().getIdentifier(), "Geyser's own presets can be set again");

            packets.clear();
            camera.forceCameraPerspective(CameraPerspective.FREE);
            assertTrue(packets.isEmpty(), "The camera is already a free one, so this does not throw");
        });
    }

    @Test
    void aCameraPositionCanFaceAPosition() {
        withCamera(camera -> {
            Vector3f facing = Vector3f.from(4, 64, 4);
            camera.sendCameraPosition(new GeyserCameraPosition.Builder()
                .position(POSITION).facingPosition(facing).renderPlayerEffects(true).build());

            CameraSetInstruction set = onlyPacket().getSetInstruction();
            assertEquals("geyser:free_effects", set.getPreset().getIdentifier());
            assertEquals(POSITION, set.getPos());
            assertEquals(facing, set.getFacing());
            assertNull(set.getRot(), "The client turns to the position, so no rotation is sent with it");
            assertNull(set.getEase());
        });
    }

    @Test
    void aCameraPositionDropsTheEntityLookedAt() {
        withCamera(camera -> {
            camera.setCamera(freeLookingAt(entity(5)));
            packets.clear();
            sentImmediately.clear();

            camera.sendCameraPosition(new GeyserCameraPosition.Builder().position(POSITION).playerPositionForAudio(true).build());
            CameraInstructionPacket packet = assertInstanceOf(CameraInstructionPacket.class, packets.get(packets.size() - 1));
            assertTrue(packet.getRemoveTarget().orElse(false), "The target is taken off the camera being left");
            assertNull(packet.getTargetInstruction());
            assertNull(camera.lookingAt());
        });
    }

    @Test
    void itemFramesCannotBeFollowedOrLookedAt() {
        withCamera(camera -> {
            ItemFrameEntity frame = mock(ItemFrameEntity.class);
            when(frame.getSession()).thenReturn(session);
            when(frame.isValid()).thenReturn(true);

            camera.setCamera(free());
            packets.clear();
            assertThrows(IllegalArgumentException.class, () -> camera.setCamera(new GeyserCameraSet.Free.Builder(GeyserCameraPreset.FREE).lookAt(frame).build()));
            assertNull(camera.lookingAt());

            camera.setCamera(GeyserCameraPreset.FOLLOW_ORBIT);
            packets.clear();
            assertThrows(IllegalArgumentException.class, () -> camera.setCamera(following(GeyserCameraPreset.FOLLOW_ORBIT, frame)));
            assertNull(camera.attachedEntity());
            assertTrue(packets.isEmpty(), "Nothing is sent for an entity the client does not have");
        });
    }

    @Test
    void aRejectedLookAtOffsetLeavesTheBuilderAsItWas() {
        withCamera(camera -> {
            Entity first = entity(5);
            GeyserCameraSet.Free.Builder builder = new GeyserCameraSet.Free.Builder(GeyserCameraPreset.FREE).lookAt(first, Vector3f.UP);
            assertThrows(IllegalArgumentException.class, () -> builder.lookAt(entity(6), Vector3f.from(Float.NaN, 0, 0)));

            FreeCameraSet set = builder.build();
            assertSame(first, set.lookAt());
            assertEquals(Vector3f.UP, set.lookAtOffset());
        });
    }
}