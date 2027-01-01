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

import org.geysermc.geyser.api.bedrock.camera.CameraPerspective;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;

/**
 * The camera presets that every Bedrock client has built in. Custom presets inherit from one of these, or from another
 * custom preset of the same kind. These replace the deprecated {@link CameraPerspective}.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public final class CameraPresets {

    /**
     * The normal first person camera.
     *
     * @since 2.13.0
     */
    public static final PerspectivePreset FIRST_PERSON = builtIn(PerspectivePreset.class, "first_person");

    /**
     * The normal third person camera, behind the player.
     *
     * @since 2.13.0
     */
    public static final PerspectivePreset THIRD_PERSON = builtIn(PerspectivePreset.class, "third_person");

    /**
     * The normal third person camera, in front of the player.
     *
     * @since 2.13.0
     */
    public static final PerspectivePreset THIRD_PERSON_FRONT = builtIn(PerspectivePreset.class, "third_person_front");

    /**
     * A camera at a fixed position and rotation, away from the player.
     *
     * @since 2.13.0
     */
    public static final FreePreset FREE = builtIn(FreePreset.class, "free");

    /**
     * A camera that orbits the player or attached entity. The first time it is activated in a session, the client
     * turns the player to this preset's own starting rotation (1.26.70). A custom {@link OrbitPreset} only turns the
     * player if it sets a {@link OrbitPreset.Builder#startingRotation(float, float) starting rotation}.
     *
     * @since 2.13.0
     */
    public static final OrbitPreset FOLLOW_ORBIT = builtIn(OrbitPreset.class, "follow_orbit");

    /**
     * A camera that follows the player or attached entity from a fixed angle.
     *
     * @since 2.13.0
     */
    public static final BoomPreset FIXED_BOOM = builtIn(BoomPreset.class, "fixed_boom");

    private static <T extends CameraPreset> T builtIn(Class<T> kind, String path) {
        return GeyserApi.api().provider(kind, Identifier.of("minecraft", path));
    }

    private CameraPresets() {
    }
}
