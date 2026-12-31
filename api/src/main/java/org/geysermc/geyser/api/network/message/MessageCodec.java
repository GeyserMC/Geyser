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

import org.geysermc.geyser.api.GeyserApi;
import org.jetbrains.annotations.ApiStatus;

import java.util.UUID;

/**
 * A codec for encoding and decoding messages.
 * 
 * @param <T> the type of {@link MessageBuffer} used for encoding and decoding
 * @since 2.13.0
 */
@ApiStatus.Experimental
public interface MessageCodec<T extends MessageBuffer> {

    /**
     * Reads a boolean value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the boolean value read
     */
    boolean readBoolean(T buffer);

    /**
     * Reads a byte value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the byte value read
     */
    byte readByte(T buffer);

    /**
     * Reads a short value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the short value read
     */
    short readShort(T buffer);

    /**
     * Reads an integer value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the integer value read
     */
    int readInt(T buffer);

    /**
     * Reads a float value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the float value read
     */
    float readFloat(T buffer);

    /**
     * Reads a double value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the double value read
     */
    double readDouble(T buffer);

    /**
     * Reads a long value from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the long value read
     */
    long readLong(T buffer);

    /**
     * Reads a variable-length integer from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the variable-length integer read
     */
    int readVarInt(T buffer);

    /**
     * Reads an unsigned variable-length integer from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the unsigned variable-length integer read
     */
    int readUnsignedVarInt(T buffer);

    /**
     * Reads a variable-length long from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the variable-length long read
     */
    long readVarLong(T buffer);
    
    /**
     * Reads an unsigned variable-length long from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the unsigned variable-length long read
     */
    long readUnsignedVarLong(T buffer);

    /**
     * Reads a string from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the string read
     */
    String readString(T buffer);

    /**
     * Reads a string from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @param maxLength the maximum length of the string to read
     * @return the string read
     */
    String readString(T buffer, int maxLength);

    /**
     * Reads a UUID from the {@link T buffer}.
     *
     * @param buffer the buffer to read from
     * @return the UUID read
     */
    UUID readUuid(T buffer);

    /**
     * Writes a boolean value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the boolean value to write
     */
    void writeBoolean(T buffer, boolean value);

    /**
     * Writes a byte value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the byte value to write
     */
    void writeByte(T buffer, byte value);

    /**
     * Writes a short value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the short value to write
     */
    void writeShort(T buffer, short value);

    /**
     * Writes an integer value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the integer value to write
     */
    void writeInt(T buffer, int value);

    /**
     * Writes a float value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the float value to write
     */
    void writeFloat(T buffer, float value);

    /**
     * Writes a double value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the double value to write
     */
    void writeDouble(T buffer, double value);

    /**
     * Writes a long value to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the long value to write
     */
    void writeLong(T buffer, long value);

    /**
     * Writes a variable-length integer to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the variable-length integer to write
     */
    void writeVarInt(T buffer, int value);

    /**
     * Writes an unsigned variable-length integer to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the unsigned variable-length integer to write
     */
    void writeUnsignedVarInt(T buffer, int value);

    /**
     * Writes a variable-length long to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the variable-length long to write
     */
    void writeVarLong(T buffer, long value);

    /**
     * Writes an unsigned variable-length long to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the unsigned variable-length long to write
     */
    void writeUnsignedVarLong(T buffer, long value);

    /**
     * Writes a string to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param value the string to write
     */
    void writeString(T buffer, String value);
    
    /**
     * Writes a UUID to the {@link T buffer}.
     *
     * @param buffer the buffer to write to
     * @param uuid the UUID to write
     */
    void writeUuid(T buffer, UUID uuid);

    /**
     * Creates a new buffer instance.
     *
     * @return a new buffer
     */
    T createBuffer();

    /**
     * Creates a new buffer instance with the given data.
     *
     * @param data the byte array to initialize the buffer with
     * @return a new buffer initialized with the provided data
     */
    T createBuffer(byte[] data);

    /**
     * Gets a provided {@link MessageCodec} for the given type.
     *
     * @param type the type of message codec to get
     * @param options the encoder options
     * @param <T> the type of message codec to get
     * @param <C> the type of message codec to get
     * @return the provided message codec
     * @throws IllegalArgumentException if no provider is found
     */
    static <T, C extends MessageCodec<MessageBuffer.Wrapped<T>>> C provided(Class<T> type, EncoderOptions... options) {
        return GeyserApi.api().provider(MessageCodec.class, type, options);
    }

    /**
     * Options for the encoder.
     */
    enum EncoderOptions {
        /**
         * Little endian encoding, as used by Bedrock Edition. Without this
         * option, the codec uses big endian encoding, as used by Java Edition.
         */
        LITTLE_ENDIAN
    }
}
