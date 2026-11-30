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

package org.geysermc.geyser.pack;

import com.google.gson.JsonElement;
import net.kyori.adventure.text.Component;
import org.geysermc.geyser.item.exception.InvalidCustomMappingsFileException;
import org.geysermc.geyser.registry.mappings.util.MappingsUtil;
import org.geysermc.geyser.registry.mappings.util.NodeReader;
import org.geysermc.geyser.text.GeyserLocale;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public record GeyserMetadata(Optional<String> name, Optional<String> description,
                             Optional<String> license, List<String> authors,
                             Optional<String> contact) {

    public static GeyserMetadata read(JsonElement object, String context) throws InvalidCustomMappingsFileException {
        Optional<String> name = MappingsUtil.readOptional(object, "name", NodeReader.NON_EMPTY_STRING, context, "metadata");
        Optional<String> description = MappingsUtil.readOptional(object, "description", NodeReader.NON_EMPTY_STRING, context, "metadata");
        Optional<String> license = MappingsUtil.readOptional(object, "license", NodeReader.NON_EMPTY_STRING, context, "metadata");
        List<String> authors = MappingsUtil.readOptionalArray(object, "authors", NodeReader.NON_EMPTY_STRING, context, "metadata");
        Optional<String> contact = MappingsUtil.readOptional(object, "contact", NodeReader.NON_EMPTY_STRING, context, "metadata");
        return new GeyserMetadata(name, description, license, authors, contact);
    }

    public Component createTooltip(Path source, String locale) {
        Component tooltip = Component.text(name.orElseGet(() -> source.getFileName().toString()));
        Component separator = Component.text(GeyserLocale.getPlayerLocaleString("geyser.commands.packs.separator", locale)).appendNewline();

        if (hasAnyInformation()) {
            if (description.isPresent() || name.isPresent()) {
                if (description.isPresent()) {
                    tooltip = tooltip.appendNewline().append(Component.text(description.get()));
                }
                if (name.isPresent()) {
                    // If name exists it's used as title, so put the source here
                    tooltip = tooltip.appendNewline().appendNewline().append(Component.text(GeyserLocale.getPlayerLocaleString("geyser.commands.packs.source", locale, source.getFileName())));
                }
                tooltip = tooltip.append(separator);
            }

            if (!authors.isEmpty()) {
                tooltip = tooltip.appendNewline().append(Component.text(GeyserLocale.getPlayerLocaleString("geyser.commands.packs.authors", locale, String.join(", ", authors))));
            }
            if (license.isPresent()) {
                tooltip = tooltip.appendNewline().append(Component.text(GeyserLocale.getPlayerLocaleString("geyser.commands.packs.license", locale, license.get())));
            }
            if (contact.isPresent()) {
                tooltip = tooltip.appendNewline().append(Component.text(GeyserLocale.getPlayerLocaleString("geyser.commands.packs.contact", locale, contact.get())));
            }
        }
        return tooltip;
    }

    private boolean hasAnyInformation() {
        return name.isPresent() || description.isPresent() || license.isPresent() || !authors.isEmpty()
            || contact.isPresent();
    }
}
