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

package org.geysermc.geyser.session.cache;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitionData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitions;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.geysermc.geyser.api.biome.custom.CustomBiomeDefinition;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.level.JavaBiome;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.level.BiomeTranslator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Maps the session's Java biomes to the custom Bedrock biomes sent to the client. Once sent, a
 * definition keeps its id for the whole session, since loaded chunks may still use it.
 */
public final class CustomBiomeCache {
    // 65535 marks a vanilla biome on the wire; the client rejects custom ids outside this range
    private static final int FIRST_ID = 30000;
    private static final int LAST_ID = 65534;

    private final GeyserSession session;
    private final Map<Identifier, BiomeDefinitionData> definitions = new LinkedHashMap<>();
    private final Int2IntMap bedrockIds = new Int2IntOpenHashMap();

    public CustomBiomeCache(GeyserSession session) {
        this.session = session;
        this.bedrockIds.defaultReturnValue(BiomeTranslator.UNKNOWN_BIOME);
    }

    /**
     * The custom Bedrock biome id for a Java biome network id, or -1 when it has none.
     */
    public int bedrockId(int javaId) {
        return bedrockIds.get(javaId);
    }

    /**
     * The biome definitions to send when the client spawns.
     */
    public BiomeDefinitions loginDefinitions() {
        return definitions.isEmpty() ? Registries.BIOMES.get() : withVanilla();
    }

    /**
     * Called when a configuration phase starts. Definitions the client hasn't received yet were
     * built against the previous registry, and a form can spawn the client before the new one arrives.
     */
    public void startConfiguration() {
        if (!session.isSentSpawnPacket()) {
            definitions.clear();
            bedrockIds.clear();
        }
    }

    /**
     * Matches the registered custom biomes against the session's Java biome registry, at the end of
     * each configuration phase. Once the client has spawned, new definitions are sent right away,
     * along with the earlier ones so those keep their ids.
     */
    public void reconcile() {
        bedrockIds.clear();
        Map<Identifier, CustomBiomeDefinition> catalogue = Registries.CUSTOM_BIOMES.get();
        if (catalogue.isEmpty()) {
            return;
        }

        int sent = definitions.size();
        List<String> skipped = new ArrayList<>();
        session.javaRegistries().registry(JavaRegistries.BIOME).forEachEntry(entry -> {
            CustomBiomeDefinition definition = catalogue.get(Identifier.of(entry.key().asString()));
            if (definition == null) {
                return;
            }
            JavaBiome biome = entry.data();
            BiomeDefinitionData data = definitions.get(definition.bedrockIdentifier());
            if (data == null) {
                int id = FIRST_ID + definitions.size();
                if (id > LAST_ID || !Float.isFinite(biome.temperature()) || !Float.isFinite(biome.downfall())) {
                    skipped.add(entry.key().asString());
                    return;
                }
                data = toData(id, definition, biome);
                definitions.put(definition.bedrockIdentifier(), data);
            } else if (data.getTemperature() != biome.temperature() || data.getDownfall() != biome.downfall()
                    || data.isRain() != biome.hasPrecipitation()) {
                // Sent earlier with another backend's climate, which the client keeps
                skipped.add(entry.key().asString());
                return;
            }
            bedrockIds.put(entry.id(), (int) data.getId());
        });

        if (definitions.size() > sent && session.isSentSpawnPacket()) {
            BiomeDefinitionListPacket packet = new BiomeDefinitionListPacket();
            packet.setBiomes(withVanilla());
            session.sendUpstreamPacket(packet);
        }
        if (!skipped.isEmpty()) {
            session.getGeyser().getLogger().debug("Custom biomes for " + session.bedrockUsername()
                + " use vanilla fallbacks, as they ran out of ids or have climate the client can't take: " + skipped);
        }
    }

    private static BiomeDefinitionData toData(int id, CustomBiomeDefinition definition, JavaBiome biome) {
        // Wire values without a Java equivalent come from plains; chunk generation data only matters
        // when the client generates terrain itself
        BiomeDefinitionData plains = Registries.BIOMES.get().getDefinitions().get("minecraft:plains");
        List<String> tags = definition.tags().isEmpty() ? null : List.copyOf(definition.tags());
        return new BiomeDefinitionData(id, biome.temperature(), biome.downfall(), plains.getFoliageSnow(),
            plains.getDepth(), plains.getScale(), plains.getMapWaterColor(), biome.hasPrecipitation(), tags, null);
    }

    private BiomeDefinitions withVanilla() {
        Map<String, BiomeDefinitionData> all = new LinkedHashMap<>(Registries.BIOMES.get().getDefinitions());
        definitions.forEach((identifier, data) -> all.put(identifier.toString(), data));
        return new BiomeDefinitions(all);
    }
}
