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

import org.jetbrains.annotations.ApiStatus;

/**
 * How movement input is read while a camera is active.
 * <p>
 * A class with constants rather than an enum, so schemes the client adds later can be added without breaking
 * switches over them.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public final class CameraControlScheme {
    /**
     * The default: forward moves where the player faces, left and right strafe, and the mouse turns the player, like
     * normal first person.
     *
     * @since 2.13.0
     */
    public static final CameraControlScheme LOCKED_PLAYER_RELATIVE_STRAFE = new CameraControlScheme("LOCKED_PLAYER_RELATIVE_STRAFE");

    /**
     * Forward moves where the camera faces, and the player turns towards the direction of movement.
     *
     * @since 2.13.0
     */
    public static final CameraControlScheme CAMERA_RELATIVE = new CameraControlScheme("CAMERA_RELATIVE");

    /**
     * Forward moves where the camera faces, left and right strafe without turning, and the player looks towards the
     * mouse or touch point.
     *
     * @since 2.13.0
     */
    public static final CameraControlScheme CAMERA_RELATIVE_STRAFE = new CameraControlScheme("CAMERA_RELATIVE_STRAFE");

    /**
     * Forward moves where the player faces, and left and right turn the player.
     *
     * @since 2.13.0
     */
    public static final CameraControlScheme PLAYER_RELATIVE = new CameraControlScheme("PLAYER_RELATIVE");

    /**
     * Forward moves where the player faces, left and right strafe without turning, and the player looks towards the
     * mouse or touch point.
     *
     * @since 2.13.0
     */
    public static final CameraControlScheme PLAYER_RELATIVE_STRAFE = new CameraControlScheme("PLAYER_RELATIVE_STRAFE");

    private final String id;

    private CameraControlScheme(String id) {
        this.id = id;
    }

    /**
     * Internal use only; don't depend on these values being consistent.
     */
    @ApiStatus.Internal
    public String id() {
        return id;
    }

    @Override
    public String toString() {
        return id;
    }
}
