/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.inventory;

import lombok.Getter;
import lombok.Setter;
import net.kyori.adventure.text.Component;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundRenameItemPacket;

/**
 * Used to determine if rename packets should be sent and stores
 * the expected level cost for AnvilInventoryUpdater
 */
@Getter @Setter
public class AnvilContainer extends Container {
    /**
     * Stores the level cost received as a window property from Java
     */
    private int javaLevelCost = 0;
    /**
     * A flag to specify whether javaLevelCost can be used as it can
     * be outdated or not sent at all.
     */
    private boolean useJavaLevelCost = false;

    /**
     * The new name of the item as received from Bedrock
     */
    @Nullable
    private String newName = null;

    private GeyserItemStack lastInput = GeyserItemStack.EMPTY;
    private GeyserItemStack lastMaterial = GeyserItemStack.EMPTY;

    private int lastTargetSlot = -1;

    public AnvilContainer(GeyserSession session, String title, int id, int size, ContainerType containerType) {
        super(session, title, id, size, containerType);
    }

    /**
     * @return the name to use instead for renaming.
     */
    public String checkForRename(GeyserSession session, String rename) {
        String correctRename;
        newName = rename;

        if (!isNameUnchanged(session, rename)) {
            // Strip out formatting unless legacy codes are allowed
            String plainNewName = MessageTranslator.convertIncomingToPlainText(rename);
            correctRename = plainNewName;
            // Java Edition sends a packet every time an item is renamed even slightly in GUI. Fortunately, this works out for us now
            ServerboundRenameItemPacket renameItemPacket = new ServerboundRenameItemPacket(plainNewName);
            session.sendDownstreamGamePacket(renameItemPacket);
        } else {
            // Restore formatting for item since we're not renaming
            correctRename = bedrockInputName(session);
            // Java Edition sends the original custom name when not renaming,
            // if there isn't a custom name an empty string is sent
            Component originalName = ItemTranslator.getJavaCustomName(getInput().getComponents());
            ServerboundRenameItemPacket renameItemPacket = new ServerboundRenameItemPacket(
                MessageTranslator.convertToPlainText(originalName, session.locale()));
            session.sendDownstreamGamePacket(renameItemPacket);
        }

        useJavaLevelCost = false;
        return correctRename;
    }

    /**
     * Whether a name from Bedrock's text field keeps the input's name, as Java decides it: a blank name only removes
     * a custom_name, any other name renames unless it is the hover name
     * (<a href="https://mcsrc.dev/2/26.3/net/minecraft/world/inventory/AnvilMenu#L226">AnvilMenu#createResult</a>).
     * The client fills the field with the name Geyser sent, codes included, so that exact text is unchanged too, even
     * when legacy codes aren't stripped.
     */
    public boolean isNameUnchanged(GeyserSession session, String rename) {
        if (rename.equals(bedrockInputName(session))) {
            return true;
        }
        GeyserItemStack input = getInput();
        String plainRename = MessageTranslator.convertIncomingToPlainText(rename);
        if (plainRename.isBlank()) {
            return input.getComponent(DataComponentTypes.CUSTOM_NAME) == null;
        }
        Component hoverName = ItemTranslator.getHoverName(input.getComponents(), session.getItemMappings().getMapping(input.getJavaId()));
        return hoverName != null && plainRename.equals(MessageTranslator.convertToPlainText(hoverName, session.locale()));
    }

    /**
     * @return the input item's name exactly as Geyser shows it on Bedrock, or an empty string if the client names it
     * itself or Geyser only sends the translated name of an item the client doesn't have
     */
    public String bedrockInputName(GeyserSession session) {
        GeyserItemStack input = getInput();
        DataComponents components = input.getComponents();
        ItemMapping mapping = session.getItemMappings().getMapping(input.getJavaId());
        if (ItemTranslator.getJavaCustomName(components) == null && (components == null || mapping.getJavaItem().javaName(components) == null)) {
            return "";
        }
        String name = ItemTranslator.getCustomName(session, components, mapping);
        return name == null ? "" : name;
    }

    public GeyserItemStack getInput() {
        return getItem(0);
    }

    public GeyserItemStack getMaterial() {
        return getItem(1);
    }

    public GeyserItemStack getResult() {
        return getItem(2);
    }
}
