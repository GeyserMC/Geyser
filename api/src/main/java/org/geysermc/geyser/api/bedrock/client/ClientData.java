/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.api.bedrock.client;

import org.geysermc.geyser.api.event.bedrock.SessionLoginEvent;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Set;

/**
 * Represents what a custom Bedrock client reported about itself.
 * <p>
 * Vanilla clients are not identified and do not support any capability.
 * The data is final once {@link SessionLoginEvent} is called.
 * <p>
 * Everything a client reports can be faked, so it must not be used for
 * permissions or anti-cheat.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public interface ClientData {

    /**
     * Checks if the client identified itself as a custom client.
     *
     * @return true if the client identified itself
     */
    boolean isIdentified();

    /**
     * Gets the name of the client.
     *
     * @return the name of the client, or null if it is not identified
     */
    @Nullable String name();

    /**
     * Gets the version of the client.
     *
     * @return the version of the client, or null if it is not identified
     */
    @Nullable String version();

    /**
     * Gets the capabilities that the client supports.
     *
     * @return the capabilities of the client
     */
    Set<ClientCapability> capabilities();

    /**
     * Gets additional information that the client sent for debugging.
     *
     * @return the diagnostics of the client
     */
    Map<String, String> diagnostics();

    /**
     * Checks if the client supports the given capability, in the
     * same version or a newer one.
     *
     * @param capability the capability to check
     * @return true if the client supports the capability
     */
    boolean supports(ClientCapability capability);
}
