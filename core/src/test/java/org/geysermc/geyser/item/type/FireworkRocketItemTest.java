package org.geysermc.geyser.item.type;

import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Fireworks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class FireworkRocketItemTest {

    @Test
    void explosionRoundTripKeepsAllFields() {
        Fireworks.FireworkExplosion original = new Fireworks.FireworkExplosion(
            2, new int[]{11743532, 2437522}, new int[]{3887386}, true, true);

        NbtMap bedrockTag = FireworkRocketItem.translateExplosionToBedrock(original);
        Fireworks.FireworkExplosion translated = FireworkRocketItem.translateExplosionToJava(bedrockTag);

        assertNotNull(translated);
        assertEquals(original.getShapeId(), translated.getShapeId());
        assertArrayEquals(original.getColors(), translated.getColors());
        assertArrayEquals(original.getFadeColors(), translated.getFadeColors());
        assertEquals(original.isHasTrail(), translated.isHasTrail());
        assertEquals(original.isHasTwinkle(), translated.isHasTwinkle());
    }

    @Test
    void explosionWithoutOptionalFieldsUsesDefaults() {
        NbtMap bedrockTag = NbtMap.builder()
            .putByteArray("FireworkColor", new byte[]{1})
            .build();

        Fireworks.FireworkExplosion translated = FireworkRocketItem.translateExplosionToJava(bedrockTag);

        assertNotNull(translated);
        assertEquals(0, translated.getShapeId());
        assertArrayEquals(new int[]{11743532}, translated.getColors());
        assertArrayEquals(new int[0], translated.getFadeColors());
        assertFalse(translated.isHasTrail());
        assertFalse(translated.isHasTwinkle());
    }

    @Test
    void explosionWithoutColorsIsNotTranslated() {
        assertNull(FireworkRocketItem.translateExplosionToJava(NbtMap.builder().putByte("FireworkType", (byte) 1).build()));
    }
}
