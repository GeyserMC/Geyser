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

package org.geysermc.geyser.api.bedrock.camera;

import org.geysermc.geyser.api.bedrock.camera.preset.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.CameraPresets;
import org.geysermc.geyser.api.bedrock.camera.preset.FollowPreset;
import org.geysermc.geyser.api.bedrock.camera.preset.FreePreset;
import org.geysermc.geyser.api.bedrock.camera.preset.PerspectivePreset;
import org.checkerframework.checker.index.qual.NonNegative;
import org.cloudburstmc.math.vector.Vector3f;
import org.checkerframework.common.value.qual.IntRange;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.bedrock.SessionDefineCameraPresetsEvent;
import org.geysermc.geyser.api.event.bedrock.SessionJoinEvent;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * This interface holds all the methods that relate to a client's camera.
 * Can be accessed through {@link GeyserConnection#camera()}.
 * <p>
 * Use the camera from the {@link SessionJoinEvent} on. Changes apply in call order on the thread of the connection.
 * Getters such as {@link #currentSet()}, called from another thread, can briefly lag behind, and invalid arguments
 * throw on the calling thread.
 * <p>
 * While the player spectates an entity, Geyser shows its view. A camera switched to with
 * {@link #setCamera(CameraSet)}, {@link #sendCameraPosition(CameraPosition)} or
 * {@link #forceCameraPerspective(CameraPerspective)} replaces it, also after spectating ends, and
 * {@link #clearCameraInstructions()} brings it back. {@link #playAnimation(CameraAnimation)} pauses it, and
 * {@link #setFov(Float)} and {@link #sendCameraFade(CameraFade)} apply as usual.
 * <p>
 * A move to another dimension or world clears a free camera, since its position belongs to the old world; other
 * cameras move with the player and stay. A respawn keeps the camera, and a server switch behind a proxy clears it
 * like {@link #clearCameraInstructions()}.
 */
public interface CameraData {

    /**
     * Sends a camera fade instruction to the client.
     * If an existing camera fade is already in progress, the current fade will be prolonged.
     * Can be built using {@link CameraFade.Builder}.
     * A fade cannot be stopped early: the client lets it run to its end, also through
     * {@link #clearCameraInstructions()} (1.26.70). See {@link #isFading()}.
     *
     * @param fade the camera fade instruction to send
     */
    void sendCameraFade(CameraFade fade);

    /**
     * Sends a camera position instruction to the client.
     * If an existing camera movement is already in progress,
     * the final camera position will be the one of the latest instruction, and
     * the (optional) camera fade will be added on top of the existing fade.
     * Can be built using {@link CameraPosition.Builder}.
     * To stop reset the camera position/stop ongoing instructions, use {@link #clearCameraInstructions()}.
     *
     * @param position the camera position instruction to send
     * @deprecated since 2.13.0: use {@link #setCamera(CameraSet)} with {@link CameraPresets#FREE} instead
     */
    @Deprecated(since = "2.13.0", forRemoval = true)
    void sendCameraPosition(CameraPosition position);

    /**
     * Stops all sent camera instructions (movements and perspective locks).
     * This will not stop any camera shakes/input locks/fog effects, use the respective methods for those.
     * <p>
     * The player gets their normal camera back: the preset, the attached and looked at entity, the field of view and
     * the control scheme set through this API are dropped. A fade is not stopped: the client lets it run to its end. An
     * animation that was playing still has to run out before the next one can be played (1.26.70).
     */
    void clearCameraInstructions();

    /**
     * Forces a {@link CameraPerspective} on the client. This will prevent the client
     * from changing their camera perspective until it is unlocked via {@link #clearCameraInstructions()}.
     * <p>
     * Note: You cannot force a client into a free camera perspective with this method.
     * To do that, send a {@link CameraPosition} via {@link #sendCameraPosition(CameraPosition)} - it requires a set position
     * instead of being relative to the player.
     *
     * @param perspective the {@link CameraPerspective} to force
     * @deprecated since 2.13.0: use {@link #setCamera(CameraPreset)} with one of the {@link CameraPresets} instead
     */
    @Deprecated(since = "2.13.0", forRemoval = true)
    void forceCameraPerspective(CameraPerspective perspective);

    /**
     * Gets the client's current {@link CameraPerspective}, if one is currently forced.
     * This will return {@code null} if the client is not currently forced into a perspective.
     * If a perspective is forced, the client will not be able to change their camera perspective until it is unlocked.
     *
     * @return the forced perspective, or {@code null} if none is forced
     * @deprecated since 2.13.0: use {@link #currentPreset()} instead
     */
    @Deprecated(since = "2.13.0", forRemoval = true)
    @Nullable CameraPerspective forcedCameraPerspective();

    /**
     * Shakes the client's camera.
     * <p>
     * If the camera is already shaking with the same {@link CameraShake} type, then the additional intensity
     * will be layered on top of the existing intensity, with their own distinct durations.<br>
     * If the existing shake type is different and the new intensity/duration are not positive, the existing shake only
     * switches to the new type. Otherwise, the existing shake is completely overridden.
     *
     * @param intensity the intensity of the shake. The client has a maximum total intensity of 4.
     * @param duration the time in seconds that the shake will occur for
     * @param type the type of shake
     */
    void shakeCamera(float intensity, float duration, CameraShake type);

    /**
     * Stops all camera shakes of any type.
     */
    void stopCameraShake();

    /**
     * Adds the given fog IDs to the fog cache, then sends all fog IDs in the cache to the client.
     * <p>
     * Fog IDs can be found <a href="https://wiki.bedrock.dev/documentation/fog-ids.html">here</a>
     *
     * @param fogNameSpaces the fog IDs to add. If empty, the existing cached IDs will still be sent.
     */
    void sendFog(String... fogNameSpaces);

    /**
     * Removes the given fog IDs from the fog cache, then sends all fog IDs in the cache to the client.
     *
     * @param fogNameSpaces the fog IDs to remove. If empty, all fog IDs will be removed.
     */
    void removeFog(String... fogNameSpaces);

    /**
     * Returns an immutable copy of all fog affects currently applied to this client.
     */
    Set<String> fogEffects();

    /**
     * (Un)locks the client's camera, so that they cannot look around.
     * To ensure the camera is only unlocked when all locks are released, you must supply
     * a UUID when using method, and use the same UUID to unlock the camera.
     *
     * @param lock whether to lock the camera
     * @param owner the owner of the lock, represented with a UUID
     * @return if the camera is locked after this method call
     */
    boolean lockCamera(boolean lock, UUID owner);

    /**
     * Returns whether the client's camera is locked.
     *
     * @return whether the camera is currently locked
     */
    boolean isCameraLocked();

    /**
     * Hides a {@link GuiElement} on the client's side.
     *
     * @param element the {@link GuiElement} to hide
     */
    void hideElement(GuiElement... element);

    /**
     * Resets a {@link GuiElement} on the client's side.
     * This makes the client decide on its own - e.g. based on client settings -
     * whether to show or hide the gui element.
     * <p>
     * If no elements are specified, this will reset all currently hidden elements
     *
     * @param element the {@link GuiElement} to reset
     */
    void resetElement(GuiElement @Nullable... element);

    /**
     * Determines whether a {@link GuiElement} is currently hidden.
     *
     * @param element the {@link GuiElement} to check
     */
    boolean isHudElementHidden(GuiElement element);

    /**
     * Returns the currently hidden {@link GuiElement}s.
     *
     * @return an unmodifiable view of all currently hidden {@link GuiElement}s
     */
    Set<GuiElement> hiddenElements();

    /**
     * Switches to a preset as it is defined, dropping offsets set before. A free camera takes the preset's position and
     * rotation if it defines them, and otherwise stays where it last was.
     * The camera stops looking at or following an entity; the field of view is kept.
     *
     * @param preset one of the {@link CameraPresets}, or a preset registered in the {@link SessionDefineCameraPresetsEvent}
     * @throws IllegalArgumentException if the preset is not registered for this connection
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void setCamera(CameraPreset preset);

    /**
     * Switches to a camera. Everything in the set is sent to the client together. A set that differs from the
     * current camera only in looking at or following another entity changes only that, without setting the camera
     * again. A set that stops looking at or following an entity is set in full.
     *
     * @param camera the camera to switch to, created with {@link CameraSet#free(FreePreset)},
     *     {@link CameraSet#follow(FollowPreset)} or {@link CameraSet#perspective(PerspectivePreset)}
     * @throws IllegalArgumentException if the preset is not registered for this connection, or an entity in the set
     *     belongs to another connection, is no longer spawned or is an item frame
     * @see CameraSet
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void setCamera(CameraSet camera);

    /**
     * Builds and switches to a camera.
     *
     * @param camera the builder of the camera to switch to
     * @see #setCamera(CameraSet)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    default void setCamera(CameraSet.Builder<?, ?> camera) {
        setCamera(camera.build());
    }

    /**
     * Makes the current camera look at an entity, or stop looking at one. The current camera has to be a
     * {@link FreeCameraSet} switched to with {@code setCamera}; it is switched to again with the entity, without its
     * ease and fade. When only the entity changes, only the entity is sent to the client.
     *
     * @param entity the entity to look at, or null to stop looking at it
     * @throws IllegalArgumentException if the entity belongs to another connection, is no longer spawned or is an item
     *     frame, which is a block on Bedrock
     * @throws IllegalStateException if the current camera is not a free camera set
     * @see FreeCameraSet.Builder#lookAt(GeyserEntity)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void lookAt(@Nullable GeyserEntity entity);

    /**
     * Makes the current camera look at a point relative to the center of an entity.
     *
     * @param entity the entity to look at
     * @param offset the offset from the center of the entity
     * @throws IllegalArgumentException if the entity belongs to another connection, is no longer spawned or is an item
     *     frame, or a value of the offset is not finite
     * @throws IllegalStateException if the current camera is not a free camera set
     * @see #lookAt(GeyserEntity)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void lookAt(GeyserEntity entity, Vector3f offset);

    /**
     * Makes the current camera follow an entity instead of the player, or the player again. The current camera has to
     * be a {@link FollowCameraSet} switched to with {@code setCamera}; it is switched to again with the entity, without
     * its ease and fade. When only the entity changes, only the entity is sent to the client.
     *
     * @param entity the entity to follow, or null to follow the player again
     * @throws IllegalArgumentException if the entity belongs to another connection, is no longer spawned or is an item
     *     frame, which is a block on Bedrock
     * @throws IllegalStateException if the current camera is not a follow camera set
     * @see FollowCameraSet.Builder#attachTo(GeyserEntity)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void attachTo(@Nullable GeyserEntity entity);

    /**
     * Sets the field of view at once. The field of view stays when switching presets.
     *
     * @param fov the field of view, from 30 to 110
     * @throws IllegalArgumentException if the field of view is out of range
     * @see #setFov(Float)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    default void setFov(@IntRange(from = 30, to = 110) float fov) {
        setFov(Float.valueOf(fov));
    }

    /**
     * Sets the field of view at once, or gives the player their own field of view back. The field of view stays when
     * switching presets.
     *
     * @param fov the field of view from 30 to 110, or null to go back to the player's own setting
     * @throws IllegalArgumentException if the field of view is out of range
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void setFov(@Nullable @IntRange(from = 30, to = 110) Float fov);

    /**
     * Eases the field of view to a new value.
     *
     * @param fov the field of view, from 30 to 110
     * @param easeType how the field of view eases
     * @param easeSeconds how long the ease takes
     * @throws IllegalArgumentException if the field of view is out of range, or the ease time is negative or not finite
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void setFov(@IntRange(from = 30, to = 110) float fov, CameraEaseType easeType, @NonNegative float easeSeconds);

    /**
     * Sets how movement input is read. The control scheme stays when switching presets.
     *
     * @param scheme the control scheme, or null to go back to the current preset's own
     * @see CameraControlScheme
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    void setControlScheme(@Nullable CameraControlScheme scheme);

    /**
     * Plays a camera animation. The camera switches to the animation's preset and stops looking at an entity. Once the
     * animation ends, the camera stays at the last point of the path with the last rotation, or at the first point if
     * the progress finishes below one half. An animation whose progress finishes between the two ends jumps to that
     * point when it ends.
     * <p>
     * Only one animation can play at a time. The client merges a new animation into one that is still playing, even
     * after {@link #clearCameraInstructions()}, so a new one is not played until the previous one has run out.
     * See {@link #isAnimationPlaying()}.
     * <p>
     * The returned future completes on the thread Geyser runs this connection on, so waiting for it there with
     * {@code join()} or {@code get()} never returns; use a callback such as {@code thenAccept} instead.
     *
     * @param animation the animation to play
     * @return a future that completes with true once the animation has run out, or with false at once if it was not
     *         played because an animation is still playing, or when the player disconnects first
     * @throws IllegalArgumentException if the animation's preset is not registered for this connection
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    CompletableFuture<Boolean> playAnimation(CameraAnimation animation);

    /**
     * Builds and plays a camera animation.
     *
     * @param animation the builder of the animation to play
     * @return a future that completes with true once the animation has run out, or with false at once if it was not
     *         played
     * @see #playAnimation(CameraAnimation)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    default CompletableFuture<Boolean> playAnimation(CameraAnimation.Builder animation) {
        return playAnimation(animation.build());
    }

    /**
     * Plays an animation registered in the {@link SessionDefineCameraPresetsEvent}.
     *
     * @param animation the identifier the animation was registered with
     * @return a future that completes with true once the animation has run out, or with false at once if it was not
     *         played
     * @throws IllegalArgumentException if no animation is registered with that identifier
     * @see #playAnimation(CameraAnimation)
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    CompletableFuture<Boolean> playAnimation(Identifier animation);

    /**
     * Gets whether an animation played through this API may still be running on the client. This includes a short
     * margin for network delay.
     *
     * @return whether an animation is playing
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    boolean isAnimationPlaying();

    /**
     * Gets whether a fade sent through this API may still be showing on the client. This includes a short margin for
     * network delay.
     *
     * @return whether a fade is showing
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    boolean isFading();

    /**
     * Gets the preset last switched to through this API. While Geyser shows the spectated view, this is the preset that
     * comes back once spectating ends. After {@link #sendCameraPosition(CameraPosition)} it can be one of Geyser's own
     * {@code geyser:free_*} presets.
     *
     * @return the preset, or null if none is set
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    @Nullable CameraPreset currentPreset();

    /**
     * Gets the camera last switched to with one of the {@code setCamera} methods. It is the set as it was asked for,
     * not the camera's state now: an entity in it may have been removed since. The deprecated
     * {@link #sendCameraPosition(CameraPosition)} and {@link #forceCameraPerspective(CameraPerspective)} switch with
     * a set as well.
     *
     * @return the camera set, or null if there is none or the camera was changed in another way since, such as with
     *     {@link #playAnimation(CameraAnimation)} or {@link #clearCameraInstructions()}
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    @Nullable CameraSet currentSet();

    /**
     * Gets the entity the camera follows.
     *
     * @return the entity, or null if the camera follows the player
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    @Nullable GeyserEntity attachedEntity();

    /**
     * Gets the entity the camera looks at.
     *
     * @return the entity, or null if none
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    @Nullable GeyserEntity lookingAt();

    /**
     * Gets the field of view set through this API.
     *
     * @return the field of view, or null if the player's own setting is used
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    @Nullable @IntRange(from = 30, to = 110) Float fov();

    /**
     * Gets the control scheme set through this API.
     *
     * @return the control scheme, or null if the preset's own is used
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    @Nullable CameraControlScheme controlScheme();
}
