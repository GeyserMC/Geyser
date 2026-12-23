/*
 * Copyright (c) 2019-2024 GeyserMC. http://geysermc.org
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
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;

import java.util.Collections;
import java.util.HashMap;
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
    private volatile long animationEndsAt;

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
     * Whether an attach was ever sent. The client binds an attach to every orbit and boom preset, but a detach only
     * frees the active one, so the others keep following the entity until they are detached while active.
     */
    private boolean attachSent;
    /**
     * Orbit and boom presets detached while active since the last attach, which therefore follow the player again.
     */
    private final Set<Identifier> detachedPresets = new HashSet<>();
    private int activations;
    private volatile @Nullable CompletableFuture<Boolean> runningAnimation;
    /**
     * The last pose asked for per free preset. The client keeps each one, even through a clear, but spectating moves
     * minecraft:free, so the pose is sent again when spectating ends.
     */
    private final Map<Identifier, Pose> poses = new HashMap<>();
    /**
     * While the player spectates an entity, Geyser moves the free camera every tick. Requests then only change what is
     * recorded here, and the result is sent once spectating ends.
     */
    private boolean spectating;
    private final Set<Identifier> offsetOverridesBeforeSpectating = new HashSet<>();
    private boolean fovChangedWhileSpectating;
    /**
     * Whether spectating moved minecraft:free on the client and its pose in {@link #poses} was not sent again since.
     */
    private boolean freePoseStale;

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
                packet.setRemoveTarget(OptionalBoolean.of(true));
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
            if (!preset.equals(this.preset)) {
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

    private void switchTo(GeyserCameraSet set, CameraPresetRegistry.Entry entry, @Nullable CameraFadeInstruction fade) {
        // Checked when the set was asked for; an entity removed since is dropped
        Entity lookAt = spawned(set.lookAt());
        Entity attach = spawned(set.attachedTo());

        GeyserCameraSet current = this.currentSet;
        // Only a change to another entity: whether the client restores the set's rotation after a bare remove target is unverified
        boolean rebinds = lookAt != null || attach != null;
        if (rebinds && current != null && fade == null && !set.equals(current) && set.withoutBindings().equals(current.withoutBindings())) {
            rebind(set, lookAt, attach);
            return;
        }

        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setFadeInstruction(fade);

        CameraSetInstruction instruction = new CameraSetInstruction();
        instruction.setPreset(entry.definition());
        if (set.easeType() != null) {
            instruction.setEase(new CameraSetInstruction.EaseData(CameraEase.fromName(set.easeType().id()), set.easeSeconds()));
        }

        // The client keeps a free camera's last pose, so the preset's own pose is sent when the set has none
        CameraPresetData definedAs = entry.preset();
        if (entry.canMove()) {
            instruction.setPos(set.position() != null ? set.position() : definedAs != null ? definedAs.position() : null);
            if (set.facing() != null) {
                instruction.setFacing(set.facing());
            } else {
                Vector2f rotation = set.rotation() != null ? set.rotation() : definedAs != null ? definedAs.rotation() : null;
                instruction.setRot(rotation);
            }
            restoreFreePose(instruction, entry);
        }

        applyOffsets(instruction, entry, set);
        packet.setSetInstruction(instruction);

        // A set describes the camera completely, so an entity it does not look at or follow is dropped
        if (lookAtEntity != null && (lookAt == null || !entry.identifier().equals(preset))) {
            // The client keeps a target on the camera being left. In one packet the removal applies to that camera,
            // and the target that resendBindings adds applies to the new one.
            packet.setRemoveTarget(OptionalBoolean.of(true));
        }
        if (attachedEntity != null && attach == null) {
            packet.setDetachFromEntity(OptionalBoolean.of(true));
        }
        this.lookAtEntity = lookAt;
        this.lookAtOffset = lookAt == null ? null : set.lookAtOffset();
        this.attachedEntity = attach;
        resendBindings(packet);

        if (set.fov() != null) {
            packet.setFovInstruction(fovInstruction(set.fov(), set.fovEaseType(), set.fovEaseSeconds()));
            this.fov = set.fov();
        }

        // A set made while spectating is sent later without its fade
        if (fade != null && !spectating) {
            fadeSent(fade);
        }
        send(packet);
        activated(entry, set, Pose.of(instruction));
    }

    private static @Nullable Entity spawned(@Nullable GeyserEntity entity) {
        return entity instanceof Entity own && own.isValid() ? own : null;
    }

    /**
     * Changes only the entity looked at or followed, for a set that differs from the current one in nothing else but
     * names an entity. The client keeps the camera as it is, so no set is sent.
     */
    private void rebind(GeyserCameraSet set, @Nullable Entity lookAt, @Nullable Entity attach) {
        this.currentSet = set;
        CameraInstructionPacket packet = new CameraInstructionPacket();
        if (lookAt != null && (lookAt != lookAtEntity || !Objects.equals(set.lookAtOffset(), lookAtOffset))) {
            packet.setTargetInstruction(new CameraTargetInstruction(set.lookAtOffset(), lookAt.geyserId()));
            this.lookAtEntity = lookAt;
            this.lookAtOffset = set.lookAtOffset();
        } else if (attach != null && attach != attachedEntity) {
            packet.setAttachInstruction(new CameraAttachToEntityInstruction(attach.geyserId()));
            this.attachSent = true;
            this.detachedPresets.clear();
            this.attachedEntity = attach;
        } else {
            // Only the fade of the current set differed, and a fade happens once
            return;
        }
        send(packet);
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
        if (isAnimationPlaying() || spectating) {
            finished.complete(false);
            return;
        }

        // When the animation ends the client puts the camera at the pose of the last set, so this set carries the end pose
        CameraSetInstruction instruction = new CameraSetInstruction();
        instruction.setPreset(entry.definition());
        instruction.setPos(geyserAnimation.restingPoint());
        CameraRotationKeyFrame end = geyserAnimation.lastRotation();
        instruction.setRot(upright(end.pitch(), end.yaw()));
        restoreFreePose(instruction, entry);

        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setSetInstruction(instruction);
        packet.setSplineInstruction(geyserAnimation.toBedrock());
        if (lookAtEntity != null) {
            packet.setRemoveTarget(OptionalBoolean.of(true));
            this.lookAtEntity = null;
            this.lookAtOffset = null;
        }
        dropUnsupportedBindings(packet, entry);
        send(packet);

        long length = (long) (geyserAnimation.durationSeconds() * 1e9) + NETWORK_MARGIN;
        this.animationEndsAt = System.nanoTime() + length;
        activated(entry, null, Pose.of(instruction));

        this.runningAnimation = finished;
        session.scheduleInEventLoop(() -> finished.complete(true), length, TimeUnit.NANOSECONDS);
        if (session.isClosed()) {
            // Played after onDisconnect(), so the scheduled completion never runs
            finished.complete(false);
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
        if (entity != attachedEntity && entity != lookAtEntity) {
            return;
        }
        CameraInstructionPacket packet = new CameraInstructionPacket();
        if (entity == attachedEntity) {
            packet.setDetachFromEntity(OptionalBoolean.of(true));
            this.attachedEntity = null;
        }
        if (entity == lookAtEntity) {
            packet.setRemoveTarget(OptionalBoolean.of(true));
            this.lookAtEntity = null;
            this.lookAtOffset = null;
        }
        send(packet);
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
        poses.clear();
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
        poses.clear();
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
     * Called when the player starts spectating an entity, before the first spectating camera is sent.
     */
    public void onSpectatingStarted() {
        if (spectating) {
            return;
        }
        if (lookAtEntity != null) {
            // The spectating camera is a free camera too, and would keep looking at the entity
            CameraInstructionPacket packet = new CameraInstructionPacket();
            packet.setRemoveTarget(OptionalBoolean.of(true));
            send(packet);
        }
        this.spectating = true;
        this.offsetOverridesBeforeSpectating.clear();
        this.offsetOverridesBeforeSpectating.addAll(offsetOverrides);
        this.fovChangedWhileSpectating = false;
        this.freePoseStale = true;
    }

    /**
     * Called when the player stops spectating an entity. Sends the camera last asked for through this API without its
     * fades, eases or animations, or the player's own camera if there is none.
     */
    public void onSpectatingStopped() {
        this.spectating = false;
        // Offsets put back while spectating were never sent, so those presets may still have the old ones on the client
        offsetOverrides.addAll(offsetOverridesBeforeSpectating);

        CameraPresetRegistry.Entry entry = currentEntry();
        if (entry == null) {
            CameraInstructionPacket reset = new CameraInstructionPacket();
            if (fovChangedWhileSpectating) {
                // Sent here, since the clear is skipped when a camera was asked for in the meantime
                reset.setFovInstruction(currentFov());
            }
            handBackCamera(reset);
            updateControlScheme();
            return;
        }

        CameraSetInstruction instruction = new CameraSetInstruction();
        instruction.setPreset(entry.definition());
        Pose pose = poses.get(entry.identifier());
        if (pose != null && entry.canMove()) {
            pose.applyTo(instruction);
        }
        restoreFreePose(instruction, entry);
        applyOffsets(instruction, entry, currentSet);
        CameraInstructionPacket packet = new CameraInstructionPacket();
        packet.setSetInstruction(instruction);
        resendBindings(packet);
        if (fovChangedWhileSpectating) {
            packet.setFovInstruction(currentFov());
        }
        session.sendUpstreamPacket(packet);
        activated(entry, currentSet, null);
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
        session.scheduleInEventLoop(() -> {
            // A camera asked for in the meantime would be undone by the clear
            if (activation != this.activations || spectating) {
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
        }, 150, TimeUnit.MILLISECONDS);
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
        }
        if (attachedEntity != null) {
            packet.setAttachInstruction(new CameraAttachToEntityInstruction(attachedEntity.geyserId()));
            this.attachSent = true;
            this.detachedPresets.clear();
        }
    }

    /**
     * Frees the active preset from an entity an earlier attach may have left on it. A detach in the same tick as the
     * set still reaches the preset before it, so this waits two ticks.
     */
    private void detachLater() {
        Identifier active = this.preset;
        session.scheduleInEventLoop(() -> {
            // Sets of the same preset in the meantime, such as one every tick, must not put this off
            if (active.equals(this.preset) && attachedEntity == null && !spectating && detachedPresets.add(active)) {
                CameraInstructionPacket packet = new CameraInstructionPacket();
                packet.setDetachFromEntity(OptionalBoolean.of(true));
                session.sendUpstreamPacket(packet);
            }
        }, 100, TimeUnit.MILLISECONDS);
    }

    /**
     * Records a sent preset and brings the control scheme in line with it.
     *
     * @param pose the position and rotation the set sent, if any
     */
    private void activated(CameraPresetRegistry.Entry entry, @Nullable GeyserCameraSet set, @Nullable Pose pose) {
        this.preset = entry.identifier();
        this.currentSet = set;
        this.activations++;
        if (pose != null) {
            poses.merge(entry.identifier(), pose, (before, now) -> now.over(before));
        }
        if (attachSent && attachedEntity == null && entry.canAttach() && !detachedPresets.contains(entry.identifier())) {
            detachLater();
        }
        updateControlScheme();
    }

    /**
     * Sends a camera change, unless the player is spectating an entity. What it changed is sent when spectating ends.
     */
    private void send(CameraInstructionPacket packet) {
        if (spectating) {
            if (packet.getFovInstruction() != null || packet.getClear().orElse(false)) {
                this.fovChangedWhileSpectating = true;
            }
            return;
        }
        if (packet.getRemoveTarget().orElse(false)) {
            // The client ignores a remove target in the same batch as a teleport of the player, and the Java server
            // sends such a teleport right before spectating starts. Sent on its own right away, the remove target gets
            // a batch of its own. The one in the packet stays, so it still comes after anything queued before it.
            CameraInstructionPacket removeTarget = new CameraInstructionPacket();
            removeTarget.setRemoveTarget(OptionalBoolean.of(true));
            session.sendUpstreamPacketImmediately(removeTarget);
        }
        session.sendUpstreamPacket(packet);
    }

    /**
     * Sends the control scheme asked for, or else the current preset's own, if the client was last told another one.
     */
    private void updateControlScheme() {
        CameraPresetRegistry.Entry entry = currentEntry();
        CameraControlScheme scheme = controlScheme != null ? controlScheme
            : entry != null ? entry.defaultScheme() : CameraPresetRegistry.DEFAULT_SCHEME;
        if (scheme == sentControlScheme || spectating) {
            return;
        }
        this.sentControlScheme = scheme;
        ClientboundControlSchemeSetPacket packet = new ClientboundControlSchemeSetPacket();
        packet.setScheme(CameraPresetData.toBedrock(scheme));
        session.sendUpstreamPacket(packet);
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

    /**
     * Spectating moves minecraft:free on the client. The next set of that preset sends the parts of its last pose that
     * the set leaves out, so the camera does not stay where spectating left it.
     */
    private void restoreFreePose(CameraSetInstruction instruction, CameraPresetRegistry.Entry entry) {
        if (!freePoseStale || spectating || !entry.identifier().equals(GeyserCameraPreset.FREE.identifier())) {
            return;
        }
        this.freePoseStale = false;
        Pose known = poses.get(entry.identifier());
        if (known != null) {
            Pose sent = Pose.of(instruction);
            (sent == null ? known : sent.over(known)).applyTo(instruction);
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
     * A free camera's position and rotation as sent in a set. Null parts were left out, so the client kept them.
     */
    private record Pose(@Nullable Vector3f position, @Nullable Vector2f rotation, @Nullable Vector3f facing) {

        static @Nullable Pose of(CameraSetInstruction instruction) {
            if (instruction.getPos() == null && instruction.getRot() == null && instruction.getFacing() == null) {
                return null;
            }
            return new Pose(instruction.getPos(), instruction.getRot(), instruction.getFacing());
        }

        /**
         * The pose the client ends up with when this one is sent after {@code before} to the same preset. Parts left
         * out keep their earlier value, and a new rotation or facing replaces both.
         */
        Pose over(Pose before) {
            boolean turned = rotation != null || facing != null;
            return new Pose(position != null ? position : before.position,
                turned ? rotation : before.rotation, turned ? facing : before.facing);
        }

        void applyTo(CameraSetInstruction instruction) {
            instruction.setPos(position);
            instruction.setRot(rotation);
            instruction.setFacing(facing);
        }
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
