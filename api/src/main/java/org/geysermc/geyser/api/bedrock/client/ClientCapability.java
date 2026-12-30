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

import org.checkerframework.checker.index.qual.Positive;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.Identifier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Represents a feature that a custom Bedrock client can support.
 *
 * @since 2.13.0
 */
@ApiStatus.Experimental
public interface ClientCapability {
    /**
     * Click and hover events in chat.
     */
    ClientCapability CLICKABLE_MESSAGES = of(Identifier.of("geyser", "clickable_messages"), 1);
    /**
     * Glowing outlines with team colors.
     */
    ClientCapability GLOWING = of(Identifier.of("geyser", "glowing"), 1);
    /**
     * Effects that Bedrock does not have, such as Dolphin's Grace.
     */
    ClientCapability MOB_EFFECTS = of(Identifier.of("geyser", "mob_effects"), 1);
    /**
     * Command suggestions from the Java server.
     */
    ClientCapability COMMAND_SUGGESTIONS = of(Identifier.of("geyser", "command_suggestions"), 1);
    /**
     * Inventory clicks that are sent like on Java.
     */
    ClientCapability INVENTORY_CLICKS = of(Identifier.of("geyser", "inventory_clicks"), 1);
    /**
     * Anvil and smithing results from the Java server. Requires {@link #INVENTORY_CLICKS}.
     */
    ClientCapability SERVER_RESULTS = of(Identifier.of("geyser", "server_results"), 1);
    /**
     * Custom furnace cook times.
     */
    ClientCapability FURNACE_COOK_TIMES = of(Identifier.of("geyser", "furnace_cook_times"), 1);
    /**
     * Custom beacon base blocks.
     */
    ClientCapability BEACON_BASE_BLOCKS = of(Identifier.of("geyser", "beacon_base_blocks"), 1);
    /**
     * Invisible item frames.
     */
    ClientCapability INVISIBLE_ITEM_FRAMES = of(Identifier.of("geyser", "invisible_item_frames"), 1);
    /**
     * The full Java build height.
     */
    ClientCapability DIMENSION_HEIGHTS = of(Identifier.of("geyser", "dimension_heights"), 1);
    /**
     * Custom potion colors.
     */
    ClientCapability POTION_COLORS = of(Identifier.of("geyser", "potion_colors"), 1);
    /**
     * Sign lines that are wider than on Bedrock.
     */
    ClientCapability SIGN_TEXT = of(Identifier.of("geyser", "sign_text"), 1);

    /**
     * Gets the identifier of this capability.
     *
     * @return the identifier of this capability
     */
    Identifier identifier();

    /**
     * Gets the version of this capability.
     *
     * @return the version of this capability
     */
    @Positive
    int version();

    /**
     * Creates a new {@link ClientCapability} that belongs to an extension.
     *
     * @param extension the extension that defines this capability
     * @param capability the name of the capability
     * @param version the version of the capability
     * @return a new {@link ClientCapability} instance
     */
    static ClientCapability of(Extension extension, String capability, @Positive int version) {
        return GeyserApi.api().provider(ClientCapability.class, extension, capability, version);
    }

    /**
     * Creates a new {@link ClientCapability} that is defined by
     * someone else, such as the client.
     *
     * @param identifier the {@link Identifier} of the capability
     * @param version the version of the capability
     * @return a new {@link ClientCapability} instance
     */
    static ClientCapability of(Identifier identifier, @Positive int version) {
        return GeyserApi.api().provider(ClientCapability.class, identifier, version);
    }
}
