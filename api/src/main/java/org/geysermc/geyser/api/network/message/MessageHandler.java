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

package org.geysermc.geyser.api.network.message;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.api.network.MessageDirection;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;

/**
 * Represents a handler for processing messages.
 * <p>
 * Handlers are called on whichever thread the message passes through:
 * <ul>
 *     <li>Packets received from the network (serverbound Bedrock, clientbound Java):
 *     that connection's network thread.</li>
 *     <li>Plugin messages: the session's own thread.</li>
 *     <li>Packets being sent (clientbound Bedrock, serverbound Java): the thread
 *     that sent the packet, which may be any thread.</li>
 * </ul>
 * Handlers must not block, as they hold up the connection they are called on.
 * Work that touches session state, or that may take a while, should be moved
 * off the calling thread instead.
 *
 * @param <T> the type of message to handle
 * @since 2.13.0
 */
@FunctionalInterface
@ApiStatus.Experimental
public interface MessageHandler<T extends Message<? extends MessageBuffer>> {

    /**
     * Handles the given message in the specified direction.
     *
     * @param message the message to handle
     * @param direction the direction of the message
     * @return the state after handling the message
     */
    State handle(T message, MessageDirection direction);

    /**
     * A message handler that belongs to a specific side (clientbound or serverbound).
     *
     * @param <T> the type of message to handle
     */
    interface Sided<T extends Message<? extends MessageBuffer>> {

        /**
         * Handles the given message in the specified direction.
         *
         * @param message the message to handle
         * @return the state after handling the message
         */
        State handle(T message);
    }

    /**
     * Represents the state after handling a message.
     */
    final class State {
        /**
         * The message was handled and should not be processed further.
         */
        public static final State HANDLED = new State("HANDLED", null);
        /**
         * The message was not handled and should be passed through for further processing.
         */
        public static final State UNHANDLED = new State("UNHANDLED", null);
        /**
         * Indicates that the message has been modified but should still be
         * passed through to the next handler or processing step.
         */
        public static final State MODIFIED = new State("MODIFIED", null);

        private final String name;
        private final @Nullable Message<?> replacement;

        private State(String name, @Nullable Message<?> replacement) {
            this.name = name;
            this.replacement = replacement;
        }

        static State replace(Message<?> message) {
            return new State("REPLACED", Objects.requireNonNull(message, "message"));
        }

        /**
         * Gets the message to continue with, see {@link Message.PacketWrapped#replace(Object)}.
         *
         * @return the replacement, or null if there is none
         */
        public @Nullable Message<?> replacement() {
            return this.replacement;
        }

        @Override
        public String toString() {
            return this.name;
        }
    }
}
