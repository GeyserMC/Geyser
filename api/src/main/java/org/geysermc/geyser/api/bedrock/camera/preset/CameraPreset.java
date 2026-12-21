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

package org.geysermc.geyser.api.bedrock.camera.preset;

import org.geysermc.geyser.api.bedrock.camera.CameraAudioListener;
import org.geysermc.geyser.api.bedrock.camera.CameraControlScheme;
import org.geysermc.geyser.api.bedrock.camera.CameraData;
import org.checkerframework.common.returnsreceiver.qual.This;
import org.geysermc.geyser.api.event.bedrock.SessionDefineCameraPresetsEvent;
import org.geysermc.geyser.api.util.GenericBuilder;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A camera preset. What a preset can do depends on its kind, and each kind is its own type:
 * <ul>
 *     <li>{@link PerspectivePreset}: the player's own first or third person view</li>
 *     <li>{@link FreePreset}: a camera at a position of its own, which can look at an entity and play animations</li>
 *     <li>{@link OrbitPreset} and {@link BoomPreset}, both {@link FollowPreset}s: a camera that follows the player or
 *     another entity</li>
 * </ul>
 * The built-in presets are in {@link CameraPresets}. Custom presets are registered per connection in the
 * {@link SessionDefineCameraPresetsEvent}.
 * <p>
 * A custom preset inherits from a parent of the same kind, either one of the built-in {@link CameraPresets} or another
 * custom preset. Values left unset come from the parent, except the {@link OrbitPreset#startingRotation() starting
 * rotation}.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface CameraPreset {

    /**
     * Gets the identifier of this preset.
     *
     * @return the identifier
     * @since 2.13.0
     */
    Identifier identifier();

    /**
     * Gets the preset this one inherits from.
     *
     * @return the parent, or null for a built-in preset
     * @since 2.13.0
     */
    @Nullable CameraPreset parent();

    /**
     * Gets where sounds are heard from.
     *
     * @return the audio listener, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable CameraAudioListener audioListener();

    /**
     * Gets whether player effects such as night vision or blindness are rendered.
     *
     * @return whether player effects are rendered, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable Boolean renderPlayerEffects();

    /**
     * Gets the control scheme used while this preset is active, unless one was set with
     * {@link CameraData#setControlScheme(CameraControlScheme)}.
     *
     * @return the control scheme, or null if it comes from the parent
     * @since 2.13.0
     */
    @Nullable CameraControlScheme controlScheme();

    /**
     * The values every kind of preset has. Every value is optional; unset values come from the parent.
     *
     * @param <P> the kind of preset built
     * @param <B> the builder itself
     * @since 2.13.0
     */
    interface Builder<P extends CameraPreset, B extends Builder<P, B>> extends GenericBuilder<P> {

        /**
         * Sets where sounds are heard from.
         *
         * @param audioListener the audio listener
         * @return this builder
         * @since 2.13.0
         */
        @This
        B audioListener(CameraAudioListener audioListener);

        /**
         * Sets whether player effects are rendered.
         *
         * @param renderPlayerEffects whether player effects are rendered
         * @return this builder
         * @since 2.13.0
         */
        @This
        B renderPlayerEffects(boolean renderPlayerEffects);

        /**
         * Sets the control scheme used while this preset is active.
         *
         * @param controlScheme the control scheme
         * @return this builder
         * @since 2.13.0
         */
        @This
        B controlScheme(CameraControlScheme controlScheme);

        /**
         * Builds the preset. It still has to be registered in the {@link SessionDefineCameraPresetsEvent}.
         *
         * @return the new preset
         * @since 2.13.0
         */
        @Override
        P build();
    }
}
