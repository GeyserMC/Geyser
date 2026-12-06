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

import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.util.Identifier;

/**
 * The camera presets that every Bedrock client has built in.
 * Custom presets inherit from one of these, see {@link CameraPreset.Builder#parent(Identifier)}.
 * These replace the deprecated {@link CameraPerspective}.
 *
 * @since 2.13.0
 */
public final class CameraPresets {

    /**
     * The normal first person camera.
     *
     * @since 2.13.0
     */
    public static final Identifier FIRST_PERSON = Identifier.of("minecraft", "first_person");

    /**
     * A camera at a fixed position and rotation, away from the player.
     * This is the only built-in preset that can {@link CameraData#lookAt(GeyserEntity) look at} an entity.
     *
     * @since 2.13.0
     */
    public static final Identifier FREE = Identifier.of("minecraft", "free");

    /**
     * The normal third person camera, behind the player.
     *
     * @since 2.13.0
     */
    public static final Identifier THIRD_PERSON = Identifier.of("minecraft", "third_person");

    /**
     * The normal third person camera, in front of the player.
     *
     * @since 2.13.0
     */
    public static final Identifier THIRD_PERSON_FRONT = Identifier.of("minecraft", "third_person_front");

    /**
     * A camera that orbits the player or the {@link CameraData#attachTo(GeyserEntity) attached} entity at a set
     * {@link CameraPreset#radius() radius}. The player can turn the camera around.
     *
     * @since 2.13.0
     */
    public static final Identifier FOLLOW_ORBIT = Identifier.of("minecraft", "follow_orbit");

    /**
     * A camera that follows the player or the {@link CameraData#attachTo(GeyserEntity) attached} entity from a fixed
     * angle, like a top down or side view.
     *
     * @since 2.13.0
     */
    public static final Identifier FIXED_BOOM = Identifier.of("minecraft", "fixed_boom");

    private CameraPresets() {
    }
}
