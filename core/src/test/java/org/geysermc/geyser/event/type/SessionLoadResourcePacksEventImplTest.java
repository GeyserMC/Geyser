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

package org.geysermc.geyser.event.type;

import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.pack.ResourcePackHolder;
import org.geysermc.geyser.registry.CustomContentGeneration;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class SessionLoadResourcePacksEventImplTest {

    @Test
    void resourcePackNegotiationUsesTheSessionsPinnedGeneration() {
        GeyserImpl geyser = mock(GeyserImpl.class, RETURNS_DEEP_STUBS);
        try (var geyserInstance = mockStatic(GeyserImpl.class)) {
            geyserInstance.when(GeyserImpl::getInstance).thenReturn(geyser);
            when(geyser.getBootstrap().getConfigFolder()).thenReturn(Path.of("."));
            when(geyser.config().gameplay().enableIntegratedPack()).thenReturn(false);

            UUID oldPackId = UUID.randomUUID();
            UUID newPackId = UUID.randomUUID();
            ResourcePackHolder oldPack = mock(ResourcePackHolder.class);
            ResourcePackHolder newPack = mock(ResourcePackHolder.class);
            CustomContentGeneration oldGeneration = mock(CustomContentGeneration.class);
            CustomContentGeneration newGeneration = mock(CustomContentGeneration.class);
            when(oldGeneration.resourcePacks()).thenReturn(Map.of(oldPackId, oldPack));
            when(newGeneration.resourcePacks()).thenReturn(Map.of(newPackId, newPack));
            GeyserSession oldSession = mock(GeyserSession.class);
            GeyserSession newSession = mock(GeyserSession.class);
            when(oldSession.getContentGeneration()).thenReturn(oldGeneration);
            when(newSession.getContentGeneration()).thenReturn(newGeneration);

            SessionLoadResourcePacksEventImpl oldEvent = new SessionLoadResourcePacksEventImpl(oldSession);
            SessionLoadResourcePacksEventImpl newEvent = new SessionLoadResourcePacksEventImpl(newSession);

            assertSame(oldPack, oldEvent.getPacks().get(oldPackId));
            assertFalse(oldEvent.getPacks().containsKey(newPackId));
            assertSame(newPack, newEvent.getPacks().get(newPackId));
            assertFalse(newEvent.getPacks().containsKey(oldPackId));
        }
    }
}
