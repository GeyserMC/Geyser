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

package org.geysermc.geyser.event.type;

import org.geysermc.geyser.api.bedrock.camera.CameraAnimation;
import org.geysermc.geyser.api.bedrock.camera.CameraAnimationRegisterException;
import org.geysermc.geyser.api.bedrock.camera.CameraPreset;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.bedrock.SessionDefineCameraPresetsEvent;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.impl.camera.CameraPresetRegistry;
import org.geysermc.geyser.impl.camera.GeyserCameraAnimation;
import org.geysermc.geyser.impl.camera.GeyserCameraPreset;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class SessionDefineCameraPresetsEventImpl extends SessionDefineCameraPresetsEvent {
    private final Map<Identifier, CameraPreset> presets = new LinkedHashMap<>();
    private final Map<Identifier, CameraAnimation> animations = new LinkedHashMap<>();
    private boolean closed;

    public SessionDefineCameraPresetsEventImpl(GeyserConnection connection) {
        super(connection);
    }

    @Override
    public Map<Identifier, CameraPreset> presets() {
        return Collections.unmodifiableMap(presets);
    }

    @Override
    public void register(CameraPreset preset) {
        Objects.requireNonNull(preset, "preset cannot be null!");
        if (!(preset instanceof GeyserCameraPreset)) {
            throw new IllegalArgumentException("Camera presets must be created with CameraPreset.builder()");
        }
        if (closed) {
            throw new IllegalStateException("Camera presets were already sent to " + connection().bedrockUsername());
        }
        if (preset.equals(presets.get(preset.identifier()))) {
            return;
        }
        List<GeyserCameraPreset> withNew = new ArrayList<>(registeredPresets());
        withNew.add((GeyserCameraPreset) preset);
        // Checks the parent and duplicates against the built-in presets too
        CameraPresetRegistry.create(withNew);
        presets.put(preset.identifier(), preset);
    }

    @Override
    public Map<Identifier, CameraAnimation> animations() {
        return Collections.unmodifiableMap(animations);
    }

    @Override
    public void register(Identifier identifier, CameraAnimation animation) {
        Objects.requireNonNull(identifier, "identifier cannot be null!");
        Objects.requireNonNull(animation, "animation cannot be null!");
        if (!(animation instanceof GeyserCameraAnimation)) {
            throw new IllegalArgumentException("Camera animations must be created with CameraAnimation.builder()");
        }
        if (closed) {
            throw new IllegalStateException("Camera animations for " + connection().bedrockUsername() + " can no longer be registered");
        }
        CameraAnimation existing = animations.get(identifier);
        if (animation.equals(existing)) {
            return;
        }
        if (existing != null) {
            throw new CameraAnimationRegisterException("Camera animation " + identifier + " is already registered");
        }
        CameraPresetRegistry.Entry preset = CameraPresetRegistry.create(registeredPresets()).get(animation.preset());
        if (preset == null || !preset.canMove()) {
            throw new CameraAnimationRegisterException("Camera animation " + identifier + " needs a registered preset inheriting from minecraft:free, not " + animation.preset());
        }
        animations.put(identifier, animation);
    }

    /**
     * Called once the presets are taken for the session; later registrations would never reach the client.
     */
    public void close() {
        this.closed = true;
    }

    public Map<Identifier, GeyserCameraAnimation> registeredAnimations() {
        Map<Identifier, GeyserCameraAnimation> map = new HashMap<>(animations.size());
        animations.forEach((identifier, animation) -> map.put(identifier, (GeyserCameraAnimation) animation));
        return map;
    }

    public List<GeyserCameraPreset> registeredPresets() {
        List<GeyserCameraPreset> list = new ArrayList<>(presets.size());
        for (CameraPreset preset : presets.values()) {
            list.add((GeyserCameraPreset) preset);
        }
        return list;
    }
}
