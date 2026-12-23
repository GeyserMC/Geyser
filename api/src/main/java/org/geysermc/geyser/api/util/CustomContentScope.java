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
 */

package org.geysermc.geyser.api.util;

/**
 * The part of the Bedrock-facing custom content a refresh should rebuild.
 *
 * <p>Scopes have dependencies: skulls are custom blocks and items, so {@link #SKULLS} also rebuilds
 * {@link #BLOCKS}, {@link #ITEMS} and {@link #RESOURCE_PACKS} (the skull pack); {@link #BLOCKS} also
 * rebuilds {@link #ITEMS} (block mappings and their item forms). The content that is not rebuilt is
 * reused from the currently published generation.</p>
 */
public enum CustomContentScope {
    /**
     * Local resource packs in Geyser's packs directory, including their sounds, textures, models and
     * fonts (and the skull resource pack).
     */
    RESOURCE_PACKS,
    /**
     * Custom skulls (player heads) and their resource pack.
     */
    SKULLS,
    /**
     * Custom block definitions, block state overrides and per-version block mappings.
     */
    BLOCKS,
    /**
     * Per-version item mappings, tags and the creative inventory.
     */
    ITEMS,
    /**
     * Custom entity definitions and entity properties (including registrations made through the
     * define-entities and define-entity-properties events).
     */
    ENTITIES,
    /**
     * Every scope.
     */
    ALL
}
