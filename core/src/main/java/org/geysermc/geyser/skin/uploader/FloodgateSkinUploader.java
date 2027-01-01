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

package org.geysermc.geyser.skin.uploader;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.session.GeyserSession;

/**
 * Uploads the skins of Bedrock players so that Java players can see them.
 * Starts with the legacy skin uploader, which switches to the skin conversion api once the global api supports it.
 */
public final class FloodgateSkinUploader {
    private final GeyserImpl geyser;

    private volatile SkinUploader uploader;
    private boolean closed;

    public FloodgateSkinUploader(GeyserImpl geyser) {
        this.geyser = geyser;
        this.uploader = new LegacySkinUploader(geyser, this::switchToConverter);
    }

    public FloodgateSkinUploader start() {
        if (uploader instanceof LegacySkinUploader legacy) {
            legacy.start();
        }
        return this;
    }

    public void uploadSkin(GeyserSession session) {
        SkinUploadData data = SkinUploadData.from(session);
        if (data != null) {
            uploader.uploadSkin(session, data);
        }
    }

    public boolean isAllowSubscribers() {
        return uploader instanceof LegacySkinUploader legacy && legacy.isAllowSubscribers();
    }

    public int getId() {
        return uploader instanceof LegacySkinUploader legacy ? legacy.getId() : -1;
    }

    public @Nullable String getVerifyCode() {
        return uploader instanceof LegacySkinUploader legacy ? legacy.getVerifyCode() : null;
    }

    private synchronized void switchToConverter() {
        if (closed) {
            return;
        }
        geyser.getLogger().debug("The skin conversion api is available, switching to it");
        this.uploader = new SkinConversionUploader(geyser);
    }

    public synchronized void close() {
        closed = true;
        uploader.close();
    }
}
