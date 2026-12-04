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

package org.geysermc.geyser.api.event.bedrock;

import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimationRegisterException;
import org.geysermc.geyser.api.bedrock.camera.CameraData;
import org.geysermc.geyser.api.bedrock.camera.CameraPreset;
import org.geysermc.geyser.api.bedrock.camera.CameraPresetRegisterException;
import org.geysermc.geyser.api.bedrock.camera.CameraPresets;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.connection.ConnectionEvent;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;

/**
 * Called once for every connection, right before Geyser sends the camera presets to the client.
 * Presets registered here can be activated with {@link CameraData#setCamera(Identifier)} for the rest of the session.
 * Presets cannot be added or changed later in the session, so this is the only place to register them.
 * <p>
 * The connection's camera cannot be used inside this event yet, since the client does not have the presets. It can
 * be used from the {@link SessionJoinEvent} on.
 * <p>
 * Camera animations can be registered here too, so they can be played by identifier with
 * {@link CameraData#playAnimation(Identifier)}.
 *
 * @since 2.13.0
 */
@ApiStatus.NonExtendable
public abstract class SessionDefineCameraPresetsEvent extends ConnectionEvent {

    @ApiStatus.Internal
    public SessionDefineCameraPresetsEvent(GeyserConnection connection) {
        super(connection);
    }

    /**
     * Returns the presets registered so far for this connection.
     *
     * @return an unmodifiable map of the registered presets, by identifier
     * @since 2.13.0
     */
    public abstract Map<Identifier, CameraPreset> presets();

    /**
     * Registers a preset for this connection. A preset can inherit from one of the {@link CameraPresets} or from a
     * preset registered before it. Registering an equal preset again does nothing.
     *
     * @param preset the preset to register
     * @throws CameraPresetRegisterException if a different preset with the same identifier is already registered, or
     *     the parent is unknown
     * @throws IllegalStateException if the event has already finished
     * @since 2.13.0
     */
    public abstract void register(CameraPreset preset);

    /**
     * Returns the animations registered so far for this connection.
     *
     * @return an unmodifiable map of the registered animations, by identifier
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    public abstract Map<Identifier, CameraAnimation> animations();

    /**
     * Registers an animation for this connection, so it can be played by identifier with
     * {@link CameraData#playAnimation(Identifier)}. The animation's preset has to be registered before it.
     * Registering an equal animation again does nothing.
     *
     * @param identifier the identifier to play the animation with
     * @param animation the animation
     * @throws CameraAnimationRegisterException if a different animation with the same identifier is already
     *     registered, or the animation's preset is unknown or does not inherit from {@link CameraPresets#FREE}
     * @throws IllegalStateException if the event has already finished
     * @since 2.13.0
     */
    @ApiStatus.Experimental
    public abstract void register(Identifier identifier, CameraAnimation animation);
}
