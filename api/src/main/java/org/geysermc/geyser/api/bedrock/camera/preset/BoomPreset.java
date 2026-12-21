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

import org.checkerframework.common.returnsreceiver.qual.This;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * A preset inheriting from {@link CameraPresets#FIXED_BOOM}: a camera that follows the player or attached entity from a
 * fixed angle, like a top down or side view.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface BoomPreset extends FollowPreset {

    /**
     * {@inheritDoc}
     *
     * @since 2.13.0
     */
    @Override
    @Nullable BoomPreset parent();

    /**
     * Creates a builder for a boom preset, inheriting from {@link CameraPresets#FIXED_BOOM} unless another parent is set.
     *
     * @param identifier the identifier of the preset
     * @return a new builder
     * @throws IllegalArgumentException if the identifier uses the minecraft namespace, which is kept for built-in presets
     * @since 2.13.0
     */
    static Builder builder(Identifier identifier) {
        return GeyserApi.api().provider(Builder.class, identifier);
    }

    /**
     * The builder for a {@link BoomPreset}.
     *
     * @since 2.13.0
     */
    interface Builder extends FollowPreset.Builder<BoomPreset, Builder> {

        /**
         * Sets the preset to inherit from. Defaults to {@link CameraPresets#FIXED_BOOM}.
         *
         * @param parent a built-in or registered boom preset
         * @return this builder
         * @since 2.13.0
         */
        @This
        Builder parent(BoomPreset parent);
    }
}
