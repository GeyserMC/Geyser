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

package org.geysermc.geyser.entity;

import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class GeyserEntityDataManagerTest {

    /**
     * An entity update made while the dirty metadata is being applied must not be silently dropped.
     * <p>
     * This used to be possible because the dirty metadata map was a plain (non-thread-safe) map that was
     * iterated and then cleared by {@link GeyserEntityDataManager#apply(EntityDataMap)} while another
     * thread could still be adding to it - which could also corrupt the map's internal linked list and
     * throw an {@code IndexOutOfBoundsException} from fastutil.
     */
    @Test
    void putDuringApplyIsNotLost() {
        mockContext(() -> {
            try {
                runConcurrentApply();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void runConcurrentApply() throws InterruptedException {
        GeyserEntityDataManager manager = new GeyserEntityDataManager();
        manager.put(EntityDataTypes.NAME, "first");

        CountDownLatch applyStarted = new CountDownLatch(1);
        CountDownLatch applyCanFinish = new CountDownLatch(1);
        Map<Object, Object> applied = new HashMap<>();

        EntityDataMap destination = mock(EntityDataMap.class);
        doAnswer(invocation -> {
            // Models the start of EntityDataMap#putAll's iteration: entries added after this may not be seen.
            Map<Object, Object> snapshot = new HashMap<>((Map<?, ?>) invocation.getArgument(0));
            applyStarted.countDown();
            applyCanFinish.await(5, TimeUnit.SECONDS);
            applied.putAll(snapshot);
            return null;
        }).when(destination).putAll(any());

        Thread applyThread = new Thread(() -> manager.apply(destination), "apply");
        applyThread.start();
        assertTrue(applyStarted.await(5, TimeUnit.SECONDS));

        Thread putThread = new Thread(() -> manager.put(EntityDataTypes.NAME, "second"), "put");
        putThread.start();
        // With a thread-safe dirty metadata map this times out while apply holds the lock; without one
        // the put completes right away.
        putThread.join(500);

        applyCanFinish.countDown();
        applyThread.join(5000);
        putThread.join(5000);

        Object appliedValue = applied.get(EntityDataTypes.NAME);
        Object pendingValue = manager.get(EntityDataTypes.NAME);
        assertTrue("second".equals(appliedValue) || "second".equals(pendingValue),
                "concurrent entity data update was lost (applied=" + appliedValue + ", pending=" + pendingValue + ")");
    }
}
