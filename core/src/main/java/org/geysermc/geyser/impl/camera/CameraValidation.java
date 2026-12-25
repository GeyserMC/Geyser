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

/**
 * Checks done before a value of the camera API can reach the client. None of them lets a non finite float pass: a
 * NaN in a set freezes the picture and leaves the screen empty once the player moves, and an infinite position
 * crashes the client (1.26.70).
 */
final class CameraValidation {

    private CameraValidation() {
    }

    static Vector3f finite(Vector3f vector, String name) {
        if (!(Float.isFinite(vector.getX()) && Float.isFinite(vector.getY()) && Float.isFinite(vector.getZ()))) {
            throw new IllegalArgumentException(name + " must be finite, got " + vector);
        }
        return vector;
    }

    static Vector2f finite(Vector2f vector, String name) {
        if (!(Float.isFinite(vector.getX()) && Float.isFinite(vector.getY()))) {
            throw new IllegalArgumentException(name + " must be finite, got " + vector);
        }
        return vector;
    }

    /**
     * A Java pitch (x) and yaw (y) sent in a set or as a starting rotation. The client clamps those pitches to -90 to
     * 90 (1.26.70).
     */
    static Vector2f rotation(Vector2f rotation, String name) {
        finite(rotation, name);
        if (rotation.getX() < -90 || rotation.getX() > 90) {
            throw new IllegalArgumentException(name + " pitch must be between -90 and 90, got " + rotation.getX());
        }
        return rotation;
    }

    /**
     * The client clamps the field of view to this range (1.26.70).
     */
    static float fov(float fov) {
        return range(fov, 30, 110, "fov");
    }

    static float range(float value, float min, float max, String name) {
        if (!Float.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max + ", got " + value);
        }
        return value;
    }

    static float nonNegative(float value, String name) {
        if (!Float.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be zero or positive, got " + value);
        }
        return value;
    }
}
