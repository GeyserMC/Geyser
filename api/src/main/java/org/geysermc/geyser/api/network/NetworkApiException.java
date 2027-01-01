/*
 * Copyright (c) 2025 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.api.network;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.jetbrains.annotations.ApiStatus;

import java.io.Serial;

/**
 * Base class for all Geyser networking API failures.
 * <p>
 * Each exception carries an optional {@link #source() source} identifying who
 * is responsible for the failure (typically the extension that registered the
 * failing handler, or the extension or plugin that owns the channel involved). The {@linkplain #getMessage() detail
 * message} is written to be readable by server administrators who are not
 * developers, so they know which third party to contact.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public class NetworkApiException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final @Nullable String source;

    public NetworkApiException(@Nullable String source, String message) {
        super(formatMessage(source, message));
        this.source = source;
    }

    public NetworkApiException(@Nullable String source, String message, Throwable cause) {
        super(formatMessage(source, message), cause);
        this.source = source;
    }

    /**
     * Returns the source of this failure.
     * <p>
     * For a failing handler, message factory or message, this is the id of the
     * extension that registered or sent it. Otherwise, it is the namespace of the
     * channel involved, such as the extension id for extension-owned channels.
     * {@code null} indicates the source could not be identified.
     *
     * @return the source, or {@code null} if not known
     */
    public @Nullable String source() {
        return this.source;
    }

    private static String formatMessage(@Nullable String source, String message) {
        if (source == null || source.isBlank()) {
            return "[Geyser Network API] " + message;
        }
        return "[Geyser Network API] " + message + " (source: '" + source + "')";
    }
}
