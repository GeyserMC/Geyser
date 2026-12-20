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

package org.geysermc.geyser.registry.populator.conversion;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.v2168.Bedrock_v2168;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;

public final class ConversionHelpers {
    private static final Int2ObjectMap<ConversionHelper> HELPERS = new Int2ObjectAVLTreeMap<>();

    public static final ConversionHelper TWENTY_SIX_SIXTY = register(Bedrock_v2168.CODEC, new Bedrock26_60(null));
    public static final ConversionHelper TWENTY_SIX_FIFTY = register(Bedrock_v2193.CODEC, new Bedrock26_50(TWENTY_SIX_SIXTY));
    public static final ConversionHelper TWENTY_SIX_FORTY = register(Bedrock_v2225.CODEC, new Bedrock26_40(TWENTY_SIX_FIFTY));

    private ConversionHelpers() {}

    private static ConversionHelper register(BedrockCodec codec, ConversionHelper helper) {
        int protocolVersion = codec.getProtocolVersion();
        assert !HELPERS.containsKey(protocolVersion) : "duplicate conversion helper registered for " + protocolVersion;
        HELPERS.put(protocolVersion, helper);
        return helper;
    }

    public static ConversionHelper getForProtocolVersion(int version) {
        return HELPERS.getOrDefault(version, ConversionHelper.NOOP);
    }
}
