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

import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.CameraShakeAction;
import org.cloudburstmc.protocol.bedrock.data.CameraShakeType;
import org.cloudburstmc.protocol.bedrock.data.HudElement;
import org.cloudburstmc.protocol.bedrock.data.HudVisibility;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraAttachToEntityInstruction;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraEase;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraFadeInstruction;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraFovInstruction;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraSetInstruction;
import org.cloudburstmc.protocol.bedrock.data.camera.CameraTargetInstruction;
import org.cloudburstmc.protocol.bedrock.packet.CameraInstructionPacket;
import org.cloudburstmc.protocol.bedrock.packet.CameraShakePacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundControlSchemeSetPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayerFogPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetHudPacket;
import org.cloudburstmc.protocol.common.NamedDefinition;
import org.cloudburstmc.protocol.common.util.OptionalBoolean;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraControlScheme;
import org.geysermc.geyser.api.bedrock.camera.CameraData;
import org.geysermc.geyser.api.bedrock.camera.CameraEaseType;
import org.geysermc.geyser.api.bedrock.camera.CameraFade;
import org.geysermc.geyser.api.bedrock.camera.CameraPerspective;
import org.geysermc.geyser.api.bedrock.camera.CameraPosition;
import org.geysermc.geyser.api.bedrock.camera.preset.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.CameraRotationKeyFrame;
import org.geysermc.geyser.api.bedrock.camera.CameraSet;
import org.geysermc.geyser.api.bedrock.camera.CameraShake;
import org.geysermc.geyser.api.bedrock.camera.GuiElement;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.ItemFrameEntity;
import org.geysermc.geyser.input.InputLocksFlag;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.EntityUtils;
import org.geysermc.geyser.util.MathUtils;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class GeyserCameraData implements CameraData {
    private static final HudElement[] HUD_ELEMENT_VALUES = HudElement.values();
    private static final Set<HudElement> ALL_HUD_ELEMENTS = Set.of(HUD_ELEMENT_VALUES);

    /**
     * An array of elements to hide when the player is in spectator mode.
     * Helps with tidying up the GUI; Java-style.
     */
    private static final GuiElement[] SPECTATOR_HIDDEN_ELEMENTS = {
        GuiElement.AIR_BUBBLES_BAR,
        GuiElement.ARMOR,
        GuiElement.HEALTH,
        GuiElement.FOOD_BAR,
        GuiElement.PROGRESS_BAR,
        GuiElement.TOOL_TIPS,
        GuiElement.PAPER_DOLL,
        GuiElement.VEHICLE_HEALTH
    };

    /**
     * Added to the length of an animation or fade, in nanoseconds. Some room for network jitter, so the next animation
     * cannot reach the client before the last one ran out.
     */
    private static final long NETWORK_MARGIN = TimeUnit.MILLISECONDS.toNanos(200);
    /**
     * The timestamp of the latency packet behind a camera switch. Any value works: replies are matched by their order.
     */
    private static final long CAMERA_SWITCH_TIMESTAMP = -1357924680L;
    /**
     * Eases up to this long, in seconds, get their target only once they ended. They often follow each other every few
     * ticks, and a target removed in the frame it arrives in turns the view to yaw 0 and pitch 0 (1.26.71).
     */
    private static final float SHORT_EASE = 0.25f;

    private final GeyserSession session;

    /**
     * All fog effects that are currently applied to the client.
     */
    private final Set<String> appliedFog = new HashSet<>();

    private final Set<UUID> cameraLockOwners = new HashSet<>();

    /**
     * All currently hidden HUD elements
     */
    private final Set<GuiElement> hiddenHudElements = new HashSet<>();

    /**
     * Replaced by the session's own presets once they are sent to the client.
     */
    private volatile CameraPresetRegistry presets = CameraPresetRegistry.create(List.of());
    private volatile Map<Identifier, GeyserCameraAnimation> animations = Map.of();

    /**
     * When the last animation ends on the client, from {@link System#nanoTime()}. The client only drops an animation's
     * key frames once it runs out, so this is kept through clears and server switches.
     */
    volatile long animationEndsAt;

    /**
     * When the last fade ends on the client, from {@link System#nanoTime()}. Nothing ends a fade that is showing early,
     * not even a clear or a shorter fade after it (1.26.70).
     */
    private volatile long fadeEndsAt;

    // What the API last asked for. The client keeps most of it until Geyser undoes it.
    // Only changed on the session's event loop, where the API's changes run too; the getters read the volatile ones
    // from any thread.
    private volatile @Nullable Identifier preset;
    private volatile @Nullable GeyserCameraSet currentSet;
    private volatile @Nullable Entity attachedEntity;
    private volatile @Nullable Entity lookAtEntity;
    private @Nullable Vector3f lookAtOffset;
    private volatile @Nullable Float fov;
    private volatile @Nullable CameraControlScheme controlScheme;
    /**
     * The control scheme the client was last told to use. The client keeps it through sets and clears.
     */
    private CameraControlScheme sentControlScheme = CameraPresetRegistry.DEFAULT_SCHEME;
    /**
     * Presets last sent with offsets from a set instead of their own. The client keeps those for the preset, even
     * through a clear, so the preset's own offsets have to be sent the next time it is activated.
     */
    private final Set<Identifier> offsetOverrides = new HashSet<>();
    /**
     * Whether a target was ever sent. The client gives a target to every free preset set before, but a remove target
     * only reaches the active one, so the others keep looking at the entity until a remove target reaches them.
     */
    private boolean targetSent;
    /**
     * Whether an attach was ever sent. The client binds an attach to every orbit and boom preset, but a detach only
     * frees the active one, so the others keep following the entity until they are detached while active.
     */
    private boolean attachSent;
    /**
     * Whether the target for {@link #lookAtEntity} was sent. After an eased set it follows later.
     */
    private boolean lookAtSent;
    /**
     * What waits until the client applied a remove target, or null if there is none to wait for.
     */
    private @Nullable List<Runnable> afterRemoveTarget;
    /**
     * Run with the next PlayerAuthInputPacket, see {@link #afterClientSwitched(Runnable)}.
     */
    private final List<Runnable> afterNextAuthInput = new ArrayList<>();
    private int activations;
    private volatile @Nullable CompletableFuture<Boolean> runningAnimation;
    /**
     * While the player spectates an entity, Geyser's spectator view moves its own geysermc:spectator camera every tick.
     */
    private boolean spectating;
    /**
     * Whether a camera was switched to through the API while spectating, which replaces the spectator view until a
     * clear or the end of spectating.
     */
    private boolean spectatingOverridden;

    public GeyserCameraData(GeyserSession session) {
        this.session = session;
    }

    public void setPresets(CameraPresetRegistry presets, Map<Identifier, GeyserCameraAnimation> animations) {
        // Presets first, so no other thread can find an animation before the preset it plays with
        this.presets = presets;
        this.animations = Map.copyOf(animations);
    }

    @Override
    public void clearCameraInstructions() {
        session.ensureInEventLoop(this::clear);
    }

    private void clear() {
        // Hands the camera back to the spectator view, which takes over with its next tick
        this.spectatingOverridden = false;
        CameraInstructionPacket packet = new CameraInstructionPacket();
        if (attachedEntity != null) {
            packet.setDetachFromEntity(OptionalBoolean.of(true));
        }
        if (preset == null || spectating) {
            packet.setClear(true);
            send(packet);
        } else {
            // The clear comes later, and not at all if another camera is asked for first, so what it would reset is sent here
            if (lookAtEntity != null) {
                removeTarget();
            }
            if (fov != null) {
                packet.setFovInstruction(new CameraFovInstruction(0, 0, CameraEase.LINEAR, true));
            }
            handBackCamera(packet);
        }

        // Clear resets the target and the field of view on its own, but not the control scheme
        this.preset = null;
        this.currentSet = null;
        this.attachedEntity = null;
        this.lookAtEntity = null;
        this.lookAtOffset = null;
        this.fov = null;
        this.controlScheme = null;
        updateControlScheme();
    }

    @Override
    public void forceCameraPerspective(@NonNull CameraPerspective perspective) {
        Objects.requireNonNull(perspective, "perspective cannot be null!");

        if (perspective == CameraPerspective.FREE) {
            if (forcedCameraPerspective() == CameraPerspective.FREE) {
                return; // nothing to do
            }
            throw new IllegalArgumentException("Cannot force a stationary camera (CameraPerspective#FREE) on the player!" +
                    "Send a CameraPosition with an exact position instead");
        }

        Identifier preset = Identifier.of(perspective.id());
        // Compared on the event loop, after the switches asked for before this one
        session.ensureInEventLoop(() -> {
            if (!preset.equals(this.preset) || isSpectatorViewActive()) {
                setCamera(GeyserCameraPreset.builtIn(CameraPreset.class, preset));
            }
        });
    }

    @Override
    public @Nullable CameraPerspective forcedCameraPerspective() {
        CameraPresetRegistry.Entry entry = currentEntry();
        if (entry != null) {
            // A custom preset counts as the perspective it inherits from
            for (CameraPerspective perspective : CameraPerspective.values()) {
                if (perspective.id().equals(entry.root().toString())) {
                    return perspective;
                }
            }
        }
        return null;
    }

    @Override
    public void sendCameraFade(@NonNull CameraFade fade) {
        Objects.requireNonNull(fade, "fade cannot be null!");
        CameraFadeInstruction instruction = toBedrock(fade);
        session.ensureInEventLoop(() -> {
            CameraInstructionPacket packet = new CameraInstructionPacket();
            packet.setFadeInstruction(instruction);
            session.sendUpstreamPacket(packet);
            fadeSent(instruction);
        });
    }

    private void fadeSent(CameraFadeInstruction fade) {
        CameraFadeInstruction.TimeData time = fade.getTimeData();
        float seconds = time.getFadeInTime() + time.getWaitTime() + time.getFadeOutTime();
        long endsAt = System.nanoTime() + (long) (seconds * 1e9) + NETWORK_MARGIN;
        if (!isFading() || endsAt - fadeEndsAt > 0) {
            this.fadeEndsAt = endsAt;
        }
    }

    @Override
    public boolean isFading() {
        long endsAt = fadeEndsAt;
        return endsAt != 0 && System.nanoTime() - endsAt < 0;
    }

    @Override
    public void sendCameraPosition(@NonNull CameraPosition movement) {
        Objects.requireNonNull(movement, "movement cannot be null!");
        // Movements only work with the free preset
        NamedDefinition preset = CameraDefinitions.getByFunctionality(movement.playerPositionForAudio(), movement.renderPlayerEffects());
        // Geyser's own geyser:free_* presets have handles of their own, which are not part of the API
        GeyserCameraPreset.Free free = (GeyserCameraPreset.Free) presets.get(Identifier.of(preset.getIdentifier())).handle();
        GeyserCameraSet.Free.Builder set = new GeyserCameraSet.Free.Builder(free)
            .position(movement.position());

        CameraEaseType easeType = movement.easeType();
        if (easeType != null) {
            set.ease(easeType, movement.easeSeconds());
        }

        Vector3f facingPosition = movement.facingPosition();
        if (facingPosition != null) {
            set.facing(facingPosition);
        } else {
            set.rotation(movement.rotationX(), movement.rotationY());
        }

        // If present, also send the fade
        CameraFade fade = movement.cameraFade();
        if (fade != null) {
            set.fade(fade);
        }
        setCamera(set.build());
    }

    @Override
    public void shakeCamera(float intensity, float duration, @NonNull CameraShake type) {
        Objects.requireNonNull(type, "camera shake type must be non null!");
        CameraShakePacket packet = new CameraShakePacket();
        packet.setIntensity(intensity);
        packet.setDuration(duration);
        packet.setShakeType(type == CameraShake.POSITIONAL ? CameraShakeType.POSITIONAL : CameraShakeType.ROTATIONAL);
        packet.setShakeAction(CameraShakeAction.ADD);
        session.sendUpstreamPacket(packet);
    }

    @Override
    public void stopCameraShake() {
        CameraShakePacket packet = new CameraShakePacket();
        // CameraShakeAction.STOP removes all types regardless of the given type, but regardless it can't be null
        packet.setShakeType(CameraShakeType.POSITIONAL);
        packet.setShakeAction(CameraShakeAction.STOP);
        session.sendUpstreamPacket(packet);
    }

    @Override
    public void sendFog(String... fogNameSpaces) {
        Collections.addAll(this.appliedFog, fogNameSpaces);

        PlayerFogPacket packet = new PlayerFogPacket();
        packet.getFogStack().addAll(this.appliedFog);
        session.sendUpstreamPacket(packet);
    }

    @Override
    public void removeFog(String... fogNameSpaces) {
        if (fogNameSpaces.length == 0) {
            this.appliedFog.clear();
        } else {
            for (String id : fogNameSpaces) {
                this.appliedFog.remove(id);
            }
        }
        PlayerFogPacket packet = new PlayerFogPacket();
        packet.getFogStack().addAll(this.appliedFog);
        session.sendUpstreamPacket(packet);
    }

    @Override
    public @NonNull Set<String> fogEffects() {
        // Use a copy so that sendFog/removeFog can be called while iterating the returned set (avoid CME)
        return Set.copyOf(this.appliedFog);
    }

    @Override
    public boolean lockCamera(boolean lock, @NonNull UUID owner) {
        Objects.requireNonNull(owner, "owner cannot be null!");
        if (lock) {
            this.cameraLockOwners.add(owner);
        } else {
            this.cameraLockOwners.remove(owner);
        }

        session.setLockInput(InputLocksFlag.CAMERA, isCameraLocked());
        session.updateInputLocks();
        return isCameraLocked();
    }

    @Override
    public boolean isCameraLocked() {
        return !this.cameraLockOwners.isEmpty();
    }

    @Override
    public void hideElement(GuiElement... elements) {
        Objects.requireNonNull(elements);
        SetHudPacket packet = new SetHudPacket();
        packet.setVisibility(HudVisibility.HIDE);
        Set<HudElement> elementSet = packet.getElements();

        for (GuiElement element : elements) {
            this.hiddenHudElements.add(element);
            elementSet.add(HUD_ELEMENT_VALUES[element.id()]);
        }

        if (session.isSentSpawnPacket()) {
            session.sendUpstreamPacket(packet);
        } else {
            // Ensures hidden GUI elements properly hide when we spawn in the spectator gamemode
            session.getUpstream().queuePostStartGamePacket(packet);
        }
    }

    @Override
    public void resetElement(GuiElement... elements) {
        SetHudPacket packet = new SetHudPacket();
        packet.setVisibility(HudVisibility.RESET);
        Set<HudElement> elementSet = packet.getElements();

        if (elements != null && elements.length != 0) {
            for (GuiElement element : elements) {
                this.hiddenHudElements.remove(element);
                elementSet.add(HUD_ELEMENT_VALUES[element.id()]);
            }
        } else {
            this.hiddenHudElements.clear();
            elementSet.addAll(ALL_HUD_ELEMENTS);
        }

        session.sendUpstreamPacket(packet);
    }

    @Override
    public boolean isHudElementHidden(@NonNull GuiElement element) {
        Objects.requireNonNull(element);
        return this.hiddenHudElements.contains(element);
    }

    @Override
    public @NonNull Set<GuiElement> hiddenElements() {
        return Collections.unmodifiableSet(hiddenHudElements);
    }

    @Override
    public void setCamera(@NonNull CameraPreset preset) {
        setCamera(GeyserCameraSet.of(preset));
    }

    @Override
    public void setCamera(@NonNull CameraSet camera) {
        Objects.requireNonNull(camera, "camera cannot be null!");
        if (!(camera instanceof GeyserCameraSet set)) {
            throw new IllegalArgumentException("Camera sets must be created with CameraSet.free(), follow() or perspective()");
        }
        // Checked on the calling thread, so the caller gets the exception. The kind of set only offers what its kind of
        // preset can do, so only registration and entities are left to check.
        CameraPresetRegistry.Entry entry = requirePreset(set.preset());
        if (set.lookAt() != null) {
            requireOwnEntity(set.lookAt());
        }
        if (set.attachedTo() != null) {
            requireOwnEntity(set.attachedTo());
        }
        // A CameraFade implemented outside Geyser could throw here
        CameraFadeInstruction fade = set.fade() == null ? null : toBedrock(set.fade());
        session.ensureInEventLoop(() -> switchTo(set, entry, fade));
    }

    @Override
    public void lookAt(@Nullable GeyserEntity entity) {
        rebindCurrent(entity, null, true);
    }

    @Override
    public void lookAt(@NonNull GeyserEntity entity, @NonNull Vector3f offset) {
        Objects.requireNonNull(entity, "entity cannot be null!");
        rebindCurrent(entity, CameraValidation.finite(Objects.requireNonNull(offset, "offset cannot be null!"), "lookAt offset"), true);
    }

    @Override
    public void attachTo(@Nullable GeyserEntity entity) {
        rebindCurrent(entity, null, false);
    }

    private void rebindCurrent(@Nullable GeyserEntity entity, @Nullable Vector3f offset, boolean lookAt) {
        if (entity != null) {
            requireOwnEntity(entity);
        }
        // Checked here so the caller gets the exception, and again on the event loop against the set it changes
        if (rebound(currentSet, entity, offset, lookAt) == null) {
            throw new IllegalStateException(lookAt
                ? "Only a free camera set with setCamera can look at an entity"
                : "Only a follow camera set with setCamera can follow an entity");
        }
        session.ensureInEventLoop(() -> {
            GeyserCameraSet set = rebound(currentSet, entity, offset, lookAt);
            CameraPresetRegistry.Entry entry = set == null ? null : presets.get(set.preset().identifier());
            if (entry != null && !set.equals(currentSet)) {
                switchTo(set, entry, null);
            }
        });
    }

    /**
     * The set with another entity to look at or follow, or null if it is not of the kind that can. Its ease and fade
     * are left out: they were the transition into the set, which has happened. So is its field of view, which can have
     * changed since.
     */
    private static @Nullable GeyserCameraSet rebound(@Nullable GeyserCameraSet set, @Nullable GeyserEntity entity, @Nullable Vector3f offset, boolean lookAt) {
        if (lookAt && set instanceof GeyserCameraSet.Free free) {
            return new GeyserCameraSet.Free(free.preset(), free.position(), free.rotation(), free.facing(), null, 0, null,
                entity, entity == null ? null : offset, null, null, 0);
        }
        if (!lookAt && set instanceof GeyserCameraSet.Follow follow) {
            return new GeyserCameraSet.Follow(follow.preset(), follow.viewOffset(), follow.entityOffset(), null, 0, null,
                entity, null, null, 0);
        }
        return null;
    }

    private void switchTo(GeyserCameraSet set, CameraPresetRegistry.Entry entry, @Nullable CameraFadeInstruction fade) {
        // Checked when the set was asked for; an entity removed since is dropped
        Entity lookAt = spawned(set.lookAt());
        Entity attach = spawned(set.attachedTo());

        Identifier shown = shownPreset();
        this.spectatingOverridden = spectating;

        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setFadeInstruction(fade);

        CameraSetInstruction instruction = new CameraSetInstruction();
        instruction.setPreset(entry.definition());
        if (set.easeType() != null) {
            instruction.setEase(new CameraSetInstruction.EaseData(CameraEase.fromName(set.easeType().id()), set.easeSeconds()));
        }

        applyPose(instruction, entry, set);
        // The client does not move a camera with a target to an eased set's position, so the target follows once the
        // camera is there (1.26.70). Until then the set faces the entity.
        boolean targetAfterEase = lookAt != null && set.easeType() != null;
        if (targetAfterEase) {
            instruction.setRot(null);
            instruction.setFacing(targetPoint(lookAt, set.lookAtOffset()));
        }

        applyOffsets(instruction, entry, set);
        packet.setSetInstruction(instruction);

        boolean otherPresetMayHaveTarget = targetSent && !entry.identifier().equals(shown);
        // A set describes the camera completely, so an entity it does not look at or follow is dropped
        if (lookAtEntity != null && lookAtSent && (targetAfterEase || lookAt == null || !entry.identifier().equals(preset))) {
            // The client keeps a target on the camera being left
            removeTarget();
        }
        if (attachedEntity != null && attach == null) {
            packet.setDetachFromEntity(OptionalBoolean.of(true));
        }
        this.lookAtEntity = lookAt;
        this.lookAtOffset = lookAt == null ? null : set.lookAtOffset();
        this.attachedEntity = attach;
        resendBindings(packet);
        if (targetAfterEase) {
            packet.setTargetInstruction(null);
            this.lookAtSent = false;
        }

        if (set.fov() != null) {
            packet.setFovInstruction(fovInstruction(set.fov(), set.fovEaseType(), set.fovEaseSeconds()));
            this.fov = set.fov();
        }

        if (fade != null) {
            fadeSent(fade);
        }
        send(packet);
        activated(entry, set, shown);
        if (targetAfterEase) {
            Runnable target = () -> afterClientSwitched(() -> targetAfterEase(set, otherPresetMayHaveTarget));
            if (set.easeSeconds() > SHORT_EASE) {
                target.run();
            } else {
                session.scheduleInEventLoop(target, (long) (set.easeSeconds() * 1000) + 100, TimeUnit.MILLISECONDS);
            }
        }
    }

    /**
     * Sends the target of an eased set once the client switched to it. A target an earlier camera left on the preset is
     * removed first, and only once the client applied that, the camera moves.
     */
    private void targetAfterEase(GeyserCameraSet set, boolean removeFirst) {
        if (set != currentSet || isSpectatorViewActive() || lookAtEntity == null) {
            return;
        }
        if (removeFirst) {
            removeTarget();
        }
        CameraInstructionPacket packet = new CameraInstructionPacket();
        resendBindings(packet);
        send(packet);
    }

    private static @Nullable Entity spawned(@Nullable GeyserEntity entity) {
        return entity instanceof Entity own && own.isValid() ? own : null;
    }

    /**
     * The point a target with this offset makes the camera look at. The client counts it from the entity's Bedrock
     * position, which is at the feet of a mob and at the eyes of a player, and turns it with the entity's yaw (1.26.71).
     */
    private static Vector3f targetPoint(Entity entity, @Nullable Vector3f offset) {
        Vector3f point = positionOf(entity).up(entity.getOffset());
        return offset == null ? point : point.add(MathUtils.xYRot(offset, 0, (float) -Math.toRadians(entity.getYaw())));
    }

    /**
     * Where an entity is. Java sends no position for a passenger, so it is worked out from its vehicle.
     */
    private static Vector3f positionOf(Entity entity) {
        Entity vehicle = entity.getVehicle();
        if (vehicle == null) {
            return entity.position();
        }
        return positionOf(vehicle).up(EntityUtils.getMountedHeightOffset(vehicle) + EntityUtils.getHeightOffset(entity));
    }

    @Override
    public void setFov(@Nullable Float fov) {
        Float checked = fov == null ? null : CameraValidation.fov(fov);
        session.ensureInEventLoop(() -> {
            this.fov = checked;
            CameraInstructionPacket packet = new CameraInstructionPacket();
            packet.setFovInstruction(currentFov());
            send(packet);
        });
    }

    @Override
    public void setFov(float fov, @NonNull CameraEaseType easeType, float easeSeconds) {
        Objects.requireNonNull(easeType, "easeType cannot be null!");
        CameraValidation.fov(fov);
        CameraValidation.nonNegative(easeSeconds, "easeSeconds");
        session.ensureInEventLoop(() -> {
            CameraInstructionPacket packet = new CameraInstructionPacket();
            packet.setFovInstruction(fovInstruction(fov, easeType, easeSeconds));
            this.fov = fov;
            send(packet);
        });
    }

    @Override
    public void setControlScheme(@Nullable CameraControlScheme scheme) {
        session.ensureInEventLoop(() -> {
            this.controlScheme = scheme;
            updateControlScheme();
        });
    }

    @Override
    public CompletableFuture<Boolean> playAnimation(@NonNull CameraAnimation animation) {
        Objects.requireNonNull(animation, "animation cannot be null!");
        if (!(animation instanceof GeyserCameraAnimation geyserAnimation)) {
            throw new IllegalArgumentException("Camera animations must be created with CameraAnimation.builder()");
        }
        // A FreePreset by type: the other built-in cameras ignore the spline and stay where they are (1.26.70)
        CameraPresetRegistry.Entry entry = requirePreset(animation.preset());
        CompletableFuture<Boolean> finished = new CompletableFuture<>();
        session.ensureInEventLoop(() -> play(geyserAnimation, entry, finished));
        return finished;
    }

    private void play(GeyserCameraAnimation geyserAnimation, CameraPresetRegistry.Entry entry, CompletableFuture<Boolean> finished) {
        if (isAnimationPlaying()) {
            finished.complete(false);
            return;
        }
        Identifier shown = shownPreset();
        // An animation over the spectator view does not replace the camera from before spectating
        boolean overSpectatorView = isSpectatorViewActive();
        Identifier presetBefore = this.preset;
        GeyserCameraSet setBefore = this.currentSet;
        // Set first, so the spectator view pauses and the animation is sent
        long length = (long) (geyserAnimation.durationSeconds() * 1e9) + NETWORK_MARGIN;
        this.animationEndsAt = System.nanoTime() + length;

        // When the animation ends the client puts the camera at the pose of the last set, so this set carries the end pose
        CameraSetInstruction instruction = new CameraSetInstruction();
        instruction.setPreset(entry.definition());
        instruction.setPos(geyserAnimation.restingPoint());
        CameraRotationKeyFrame end = geyserAnimation.lastRotation();
        instruction.setRot(upright(end.pitch(), end.yaw()));

        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setSetInstruction(instruction);
        packet.setSplineInstruction(geyserAnimation.toBedrock());
        if (lookAtEntity != null) {
            removeTarget();
            this.lookAtEntity = null;
            this.lookAtOffset = null;
        }
        dropUnsupportedBindings(packet, entry);
        send(packet);
        activated(entry, null, shown);

        int activation = this.activations;
        this.runningAnimation = finished;
        Runnable ended = () -> {
            // Unless the camera was switched or cleared since
            if (overSpectatorView && activation == this.activations && this.preset != null) {
                comeBackTo(presetBefore, setBefore);
            }
            finished.complete(true);
        };
        inOrder(() -> {
            this.animationEndsAt = System.nanoTime() + length;
            session.scheduleInEventLoop(ended, length, TimeUnit.NANOSECONDS);
        });
        if (session.isClosed()) {
            // Played after onDisconnect(), so the scheduled completion never runs
            finished.complete(false);
        }
    }

    /**
     * Makes the camera from before an animation the current one again. While the player still spectates it is only
     * recorded, since the spectator view shows again.
     */
    private void comeBackTo(@Nullable Identifier preset, @Nullable GeyserCameraSet set) {
        this.preset = preset;
        this.currentSet = set;
        if (set != null) {
            this.lookAtEntity = spawned(set.lookAt());
            this.lookAtOffset = lookAtEntity == null ? null : set.lookAtOffset();
            this.attachedEntity = spawned(set.attachedTo());
        }
        if (!spectating) {
            showCurrentCamera();
        }
    }

    @Override
    public CompletableFuture<Boolean> playAnimation(@NonNull Identifier animation) {
        Objects.requireNonNull(animation, "animation cannot be null!");
        GeyserCameraAnimation registered = animations.get(animation);
        if (registered == null) {
            throw new IllegalArgumentException("Unknown camera animation " + animation + ". Animations are registered in the SessionDefineCameraPresetsEvent and can be played once it has finished");
        }
        return playAnimation(registered);
    }

    @Override
    public boolean isAnimationPlaying() {
        long endsAt = animationEndsAt;
        return endsAt != 0 && System.nanoTime() - endsAt < 0;
    }

    @Override
    public @Nullable CameraPreset currentPreset() {
        CameraPresetRegistry.Entry entry = currentEntry();
        return entry == null ? null : entry.handle();
    }

    @Override
    public @Nullable CameraSet currentSet() {
        return currentSet;
    }

    @Override
    public @Nullable GeyserEntity attachedEntity() {
        return attachedEntity;
    }

    @Override
    public @Nullable GeyserEntity lookingAt() {
        return lookAtEntity;
    }

    @Override
    public @Nullable Float fov() {
        return fov;
    }

    @Override
    public @Nullable CameraControlScheme controlScheme() {
        return controlScheme;
    }

    /**
     * Called when the session closes, after which scheduled tasks no longer run.
     */
    public void onDisconnect() {
        CompletableFuture<Boolean> animation = this.runningAnimation;
        if (animation != null) {
            animation.complete(false);
        }
    }

    /**
     * Called when an entity is removed for this session. A camera still following a removed entity shows nothing but
     * sky, also after the player moves (1.26.70).
     */
    public void onEntityRemoved(Entity entity) {
        if (entity == attachedEntity) {
            CameraInstructionPacket packet = new CameraInstructionPacket();
            packet.setDetachFromEntity(OptionalBoolean.of(true));
            send(packet);
            this.attachedEntity = null;
        }
        if (entity == lookAtEntity) {
            removeTarget();
            this.lookAtEntity = null;
            this.lookAtOffset = null;
        }
    }

    /**
     * Called when Geyser spawned an entity again on the client, as it does for changes the client cannot make in place.
     * The client's camera keeps the entity object it found when the target or attach was applied, not its id, so it
     * loses the entity with the old one (1.26.70) and the binding is sent again.
     */
    public void onEntityRespawned(Entity entity) {
        if (entity != attachedEntity && entity != lookAtEntity) {
            return;
        }
        CameraInstructionPacket packet = new CameraInstructionPacket();
        resendBindings(packet);
        send(packet);
    }

    /**
     * Called when the Java side logs in again, such as a server switch behind a proxy.
     * The client would keep the previous server's camera.
     */
    public void onServerSwitch() {
        if (preset != null || fov != null || attachedEntity != null || lookAtEntity != null
            || controlScheme != null || sentControlScheme != CameraPresetRegistry.DEFAULT_SCHEME) {
            clear();
        }
    }

    /**
     * Called when the player moves to another dimension or world, after its entities were removed. The client keeps a
     * free camera where it was, which in the new world is somewhere unrelated, so the camera goes back to the player.
     */
    public void onDimensionChange() {
        CameraPresetRegistry.Entry entry = currentEntry();
        if (entry == null || !entry.canMove()) {
            return;
        }
        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setClear(true);
        send(packet);
        if (fov != null) {
            // The clear also reset the field of view
            CameraInstructionPacket fovPacket = new CameraInstructionPacket();
            fovPacket.setFovInstruction(fovInstruction(fov, null, 0));
            send(fovPacket);
        }
        // The clear removed the target too. The player's own entity is not removed with the others.
        this.lookAtEntity = null;
        this.lookAtOffset = null;
        this.preset = null;
        this.currentSet = null;
        // The client keeps the control scheme through a clear
        updateControlScheme();
    }

    /**
     * Called when the player starts spectating an entity, before the first spectator view is sent.
     */
    public void onSpectatingStarted() {
        this.spectating = true;
    }

    /**
     * Called when the player stops spectating an entity. Unless a camera switched to in that time replaced the
     * spectator view, sends the camera from before, or the player's own camera if there is none.
     */
    public void onSpectatingStopped() {
        boolean overridden = this.spectatingOverridden;
        this.spectating = false;
        this.spectatingOverridden = false;
        // An animation is still showing, and brings the camera from before back itself if it replaced the spectator view
        boolean animating = preset != null && currentSet == null && isAnimationPlaying();
        if (!overridden && !animating) {
            showCurrentCamera();
        }
    }

    /**
     * Sends the current camera again, or gives the player their own back if there is none.
     */
    private void showCurrentCamera() {
        CameraPresetRegistry.Entry entry = currentEntry();
        if (entry == null) {
            handBackCamera(new CameraInstructionPacket());
            updateControlScheme();
            return;
        }

        // The client kept the preset's offsets, since the spectator view has a preset of its own. An animation can have
        // moved the camera, so its pose is sent again.
        CameraSetInstruction instruction = new CameraSetInstruction();
        instruction.setPreset(entry.definition());
        if (currentSet != null) {
            applyPose(instruction, entry, currentSet);
        }
        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setSetInstruction(instruction);
        resendBindings(packet);
        send(packet);
        activated(entry, currentSet, null);
    }

    /**
     * Whether Geyser's spectator view moves the camera: the player spectates an entity, and no camera switched to
     * through the API and no animation replaces it. Camera changes are then only recorded, except the field of view.
     */
    public boolean isSpectatorViewActive() {
        return spectating && !spectatingOverridden && !isAnimationPlaying();
    }

    /**
     * Hands the camera back as the default first-person preset, then clears a few ticks later to re-enable F5. Clearing directly
     * gets ignored while a camera set is still in flight, such as after a reconnect: a clear that reaches the client right after
     * a set leaves the camera on that set (1.26.70). A set instruction restores the view either way.
     */
    private void handBackCamera(CameraInstructionPacket reset) {
        CameraSetInstruction defaultCamera = new CameraSetInstruction();
        defaultCamera.setPreset(CameraDefinitions.getById(CameraPerspective.FIRST_PERSON.ordinal()));
        defaultCamera.setDefaultPreset(OptionalBoolean.of(true));
        reset.setSetInstruction(defaultCamera);
        send(reset);

        int activation = this.activations;
        inOrder(() -> session.scheduleInEventLoop(() -> {
            // A camera asked for in the meantime would be undone by the clear
            if (activation != this.activations || isSpectatorViewActive()) {
                return;
            }
            CameraInstructionPacket clear = new CameraInstructionPacket();
            clear.setClear(true);
            session.sendUpstreamPacket(clear);
            if (fov != null) {
                CameraInstructionPacket fovPacket = new CameraInstructionPacket();
                fovPacket.setFovInstruction(fovInstruction(fov, null, 0));
                session.sendUpstreamPacket(fovPacket);
            }
        }, 150, TimeUnit.MILLISECONDS));
    }

    private CameraPresetRegistry.Entry requirePreset(CameraPreset preset) {
        Objects.requireNonNull(preset, "preset cannot be null!");
        CameraPresetRegistry.Entry entry = presets.get(preset.identifier());
        if (entry == null) {
            throw new IllegalArgumentException("Unknown camera preset " + preset.identifier() + ". Presets are registered in the SessionDefineCameraPresetsEvent and can be used once it has finished");
        }
        // Has to be the preset that was registered, not another one with the same identifier
        if (!preset.equals(entry.handle())) {
            throw new IllegalArgumentException("A different camera preset is registered as " + preset.identifier() + " for this connection");
        }
        return entry;
    }

    private CameraPresetRegistry.@Nullable Entry currentEntry() {
        return preset == null ? null : presets.get(preset);
    }

    private Entity requireOwnEntity(GeyserEntity entity) {
        if (!(entity instanceof Entity own) || own.getSession() != session) {
            throw new IllegalArgumentException("The entity belongs to another connection");
        }
        if (!own.isValid()) {
            throw new IllegalArgumentException("The entity is not spawned for this connection");
        }
        if (own instanceof ItemFrameEntity) {
            // An item frame is a block on Bedrock, so the client has no entity with its id. A camera looking at one
            // turns to yaw 180 and pitch 0, and an orbit camera attached to one shows nothing but sky (1.26.70)
            throw new IllegalArgumentException("Item frames are blocks on Bedrock, the camera cannot follow or look at one");
        }
        return own;
    }

    /**
     * Detaches when the preset about to be sent cannot follow an entity.
     */
    private void dropUnsupportedBindings(CameraInstructionPacket packet, CameraPresetRegistry.Entry entry) {
        if (attachedEntity != null && !entry.canAttach()) {
            packet.setDetachFromEntity(OptionalBoolean.of(true));
            this.attachedEntity = null;
        }
    }

    /**
     * Sends the kept target and attached entity again with a set, so the camera switched to has them as well.
     */
    private void resendBindings(CameraInstructionPacket packet) {
        if (lookAtEntity != null) {
            packet.setTargetInstruction(new CameraTargetInstruction(lookAtOffset, lookAtEntity.geyserId()));
            this.targetSent = true;
            this.lookAtSent = true;
        }
        if (attachedEntity != null) {
            packet.setAttachInstruction(new CameraAttachToEntityInstruction(attachedEntity.geyserId()));
            this.attachSent = true;
        }
    }

    /**
     * Removes a target or attach an earlier camera left on the preset just switched to. A remove target or detach in
     * the same camera tick as the switch still reaches the camera before it, so this waits until the client switched.
     */
    private void dropStaleBindings(CameraPresetRegistry.Entry entry) {
        boolean stale = entry.canLookAt() ? targetSent && lookAtEntity == null : entry.canAttach() && attachSent && attachedEntity == null;
        if (!stale) {
            return;
        }
        Identifier active = entry.identifier();
        afterClientSwitched(() -> {
            if (!active.equals(shownPreset())) {
                return;
            }
            if (entry.canLookAt() && lookAtEntity == null) {
                removeTarget();
            } else if (entry.canAttach() && attachedEntity == null) {
                CameraInstructionPacket packet = new CameraInstructionPacket();
                packet.setDetachFromEntity(OptionalBoolean.of(true));
                send(packet);
            }
        });
    }

    /**
     * Removes the target from the camera shown. Whatever is sent next waits until the client applied that: in the same
     * frame it loses a new target, the rotation of a set, and all of an eased set (1.26.71).
     */
    private void removeTarget() {
        inOrder(() -> {
            if (isSpectatorViewActive()) {
                return;
            }
            CameraInstructionPacket packet = new CameraInstructionPacket();
            packet.setRemoveTarget(OptionalBoolean.of(true));
            // The client ignores a remove target in the same batch as a teleport of the player, and the Java server
            // sends such a teleport right before spectating starts. Sent on its own right away, it gets a batch of its
            // own. Queued as well, it still comes after anything queued before it.
            session.sendUpstreamPacketImmediately(packet);
            session.sendUpstreamPacket(packet);

            List<Runnable> waiting = new ArrayList<>();
            afterClientSwitched(() -> {
                this.afterRemoveTarget = null;
                waiting.forEach(this::inOrder);
            });
            this.afterRemoveTarget = waiting;
        });
    }

    /**
     * Runs a task right away, or in its turn if something waits for a remove target.
     */
    private void inOrder(Runnable task) {
        if (afterRemoveTarget == null) {
            task.run();
        } else {
            afterRemoveTarget.add(task);
        }
    }

    /**
     * Runs a task once the client applied the camera packets sent before it. The client answers the latency packet
     * while handling packets, builds its next PlayerAuthInputPacket in the next game update, and handles a packet
     * sent after that one after that update's camera tick (1.26.70).
     */
    private void afterClientSwitched(Runnable task) {
        inOrder(() -> session.sendNetworkLatencyStackPacket(CAMERA_SWITCH_TIMESTAMP, true, () -> {
            afterNextAuthInput.add(task);
            // The client of a dead player sends no PlayerAuthInputPacket (1.26.71)
            session.scheduleInEventLoop(() -> {
                if (afterNextAuthInput.remove(task)) {
                    task.run();
                }
            }, 250, TimeUnit.MILLISECONDS);
        }));
    }

    /**
     * Called for every PlayerAuthInputPacket, on the session's event loop.
     */
    public void onPlayerAuthInput() {
        if (afterNextAuthInput.isEmpty()) {
            return;
        }
        List<Runnable> tasks = List.copyOf(afterNextAuthInput);
        afterNextAuthInput.clear();
        tasks.forEach(Runnable::run);
    }

    /**
     * Records a sent preset and brings the control scheme in line with it.
     *
     * @param shown the preset the client showed before, or null for none of the API's
     */
    private void activated(CameraPresetRegistry.Entry entry, @Nullable GeyserCameraSet set, @Nullable Identifier shown) {
        this.preset = entry.identifier();
        this.currentSet = set;
        this.activations++;
        // Only a switch: a set of the preset shown, such as one every tick, finds it as it was left
        if (!entry.identifier().equals(shown)) {
            dropStaleBindings(entry);
        }
        updateControlScheme();
    }

    /**
     * The preset the client shows, or null if that is none of the API's.
     */
    private @Nullable Identifier shownPreset() {
        return isSpectatorViewActive() ? null : preset;
    }

    /**
     * Sends a camera change. While the spectator view shows, only the field of view is sent, since it does not move
     * the camera.
     */
    private void send(CameraInstructionPacket packet) {
        inOrder(() -> {
            if (!isSpectatorViewActive()) {
                session.sendUpstreamPacket(packet);
                return;
            }
            // A clear also resets the field of view
            CameraFovInstruction fovInstruction = packet.getClear().orElse(false) && fov != null
                ? new CameraFovInstruction(0, 0, CameraEase.LINEAR, true) : packet.getFovInstruction();
            if (fovInstruction != null) {
                CameraInstructionPacket fovPacket = new CameraInstructionPacket();
                fovPacket.setFovInstruction(fovInstruction);
                session.sendUpstreamPacket(fovPacket);
            }
        });
    }

    /**
     * Sends the control scheme asked for, or else the current preset's own, if the client was last told another one.
     */
    private void updateControlScheme() {
        CameraPresetRegistry.Entry entry = currentEntry();
        CameraControlScheme scheme = controlScheme != null ? controlScheme
            : entry != null ? entry.defaultScheme() : CameraPresetRegistry.DEFAULT_SCHEME;
        if (scheme == sentControlScheme || isSpectatorViewActive()) {
            return;
        }
        this.sentControlScheme = scheme;
        ClientboundControlSchemeSetPacket packet = new ClientboundControlSchemeSetPacket();
        packet.setScheme(CameraPresetData.toBedrock(scheme));
        session.sendUpstreamPacket(packet);
    }

    /**
     * Sends the set's pose. The client keeps a free camera's last pose, so the preset's own is sent when the set has none.
     */
    private static void applyPose(CameraSetInstruction instruction, CameraPresetRegistry.Entry entry, GeyserCameraSet set) {
        if (!entry.canMove()) {
            return;
        }
        CameraPresetData definedAs = entry.preset();
        instruction.setPos(set.position() != null ? set.position() : definedAs != null ? definedAs.position() : null);
        if (set.facing() != null) {
            instruction.setFacing(set.facing());
        } else {
            instruction.setRot(set.rotation() != null ? set.rotation() : definedAs != null ? definedAs.rotation() : null);
        }
    }

    /**
     * Sends the set's offsets, or the preset's own ones if an earlier set replaced them. The client keeps offsets per
     * preset, even through a clear.
     */
    private void applyOffsets(CameraSetInstruction instruction, CameraPresetRegistry.Entry entry, @Nullable GeyserCameraSet set) {
        if (set != null && (set.viewOffset() != null || set.entityOffset() != null)) {
            instruction.setViewOffset(set.viewOffset() != null ? set.viewOffset() : ownViewOffset(entry));
            instruction.setEntityOffset(set.entityOffset() != null ? set.entityOffset() : ownEntityOffset(entry));
            offsetOverrides.add(entry.identifier());
        } else {
            restoreOffsets(instruction, entry);
        }
    }

    /**
     * Sends the preset's own offsets again if an earlier set replaced them.
     */
    private void restoreOffsets(CameraSetInstruction instruction, CameraPresetRegistry.Entry entry) {
        if (offsetOverrides.remove(entry.identifier())) {
            instruction.setViewOffset(ownViewOffset(entry));
            instruction.setEntityOffset(ownEntityOffset(entry));
        }
    }

    private static Vector2f ownViewOffset(CameraPresetRegistry.Entry entry) {
        CameraPresetData preset = entry.preset();
        return preset != null && preset.viewOffset() != null ? preset.viewOffset() : Vector2f.ZERO;
    }

    private static Vector3f ownEntityOffset(CameraPresetRegistry.Entry entry) {
        CameraPresetData preset = entry.preset();
        return preset != null && preset.entityOffset() != null ? preset.entityOffset() : Vector3f.ZERO;
    }

    /**
     * The same view direction with the pitch between -90 and 90. A set clamps the pitch instead (1.26.70), so an
     * animation that ends turned over would end looking elsewhere.
     */
    static Vector2f upright(float pitch, float yaw) {
        float wrapped = pitch - 360 * (float) Math.floor((pitch + 180) / 360);
        if (wrapped > 90) {
            return Vector2f.from(180 - wrapped, yaw + 180);
        }
        if (wrapped < -90) {
            return Vector2f.from(-180 - wrapped, yaw + 180);
        }
        return Vector2f.from(wrapped, yaw);
    }

    /**
     * The field of view set through the API, or the player's own if none is.
     */
    private CameraFovInstruction currentFov() {
        return fov != null ? fovInstruction(fov, null, 0) : new CameraFovInstruction(0, 0, CameraEase.LINEAR, true);
    }

    private static CameraFovInstruction fovInstruction(float fov, @Nullable CameraEaseType easeType, float easeSeconds) {
        CameraEase ease = easeType == null ? CameraEase.LINEAR : CameraEase.fromName(easeType.id());
        return new CameraFovInstruction(fov, easeType == null ? 0 : easeSeconds, ease, false);
    }

    private static CameraFadeInstruction toBedrock(CameraFade fade) {
        CameraFadeInstruction instruction = new CameraFadeInstruction();
        instruction.setColor(fade.color());
        instruction.setTimeData(new CameraFadeInstruction.TimeData(fade.fadeInSeconds(), fade.fadeHoldSeconds(), fade.fadeOutSeconds()));
        return instruction;
    }

    /**
     * Deals with hiding hud elements while in spectator.
     *
     * @param currentlySpectator whether the player is currently in spectator mode
     * @param newGameMode the new GameMode to switch to
     */
    public void handleGameModeChange(boolean currentlySpectator, GameMode newGameMode) {
        if (newGameMode == GameMode.SPECTATOR) {
            if (!currentlySpectator) {
                hideElement(SPECTATOR_HIDDEN_ELEMENTS);
            }
        } else {
            if (currentlySpectator) {
                resetElement(SPECTATOR_HIDDEN_ELEMENTS);
            }
        }
    }
}
