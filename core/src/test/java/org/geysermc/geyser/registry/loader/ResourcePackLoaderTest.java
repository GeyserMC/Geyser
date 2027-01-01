/*
 * Copyright (c) 2019-2023 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.registry.loader;

import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.GeyserLogger;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.text.GeyserLocale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class ResourcePackLoaderTest {

    @Test
    public void testPathMatcher() {
        PathMatcher matcher = ResourcePackLoader.PACK_MATCHER;

        assertTrue(matcher.matches(Path.of("pack.mcpack")));
        assertTrue(matcher.matches(Path.of("pack.zip")));
        assertTrue(matcher.matches(Path.of("packs", "pack.mcpack")));
        assertTrue(matcher.matches(Path.of("packs", "category", "pack.mcpack")));

        assertTrue(matcher.matches(Path.of("packs", "Resource+Pack+1.2.3.mcpack")));
        assertTrue(matcher.matches(Path.of("Resource+Pack+1.2.3.mcpack")));

        assertTrue(matcher.matches(Path.of("packs", "Resource+Pack+1.2.3.zip")));
        assertTrue(matcher.matches(Path.of("Resource+Pack+1.2.3.zip")));

        assertFalse(matcher.matches(Path.of("resource.pack")));
        assertFalse(matcher.matches(Path.of("pack.7zip")));
        assertFalse(matcher.matches(Path.of("packs")));
    }

    @Test
    public void testPack() throws Exception {
        // this mcpack only contains a folder, which the manifest is in
        Path path = getResource("empty_pack.mcpack");
        ResourcePack pack = ResourcePackLoader.readPack(path).build();
        assertEquals("", pack.contentKey());
        // should probably add some more tests here related to the manifest
    }

    @Test
    public void testEncryptedPack() throws Exception {
        // this zip only contains a contents.json and manifest.json at the root
        Path path = getResource("encrypted_pack.zip");
        ResourcePack pack = ResourcePackLoader.readPack(path).build();
        assertEquals("JAGcSXcXwcODc1YS70GzeWAUKEO172UA", pack.contentKey());
    }

    @Test
    public void testManifestLocation(@TempDir Path dir) throws IOException {
        String uuid = "a4f8d1c2-0b6e-4c55-9d3a-7e2f1b8c9d01";

        assertEquals(uuid, readUuid(zip(dir, "root.zip", "manifest.json")));
        assertEquals(uuid, readUuid(zip(dir, "root_old.zip", "pack_manifest.json")));
        assertEquals(uuid, readUuid(zip(dir, "folder.zip", "MyPack/manifest.json")));
        // A root manifest wins over other folders
        assertEquals(uuid, readUuid(zip(dir, "root_and_folders.zip", "manifest.json", "__MACOSX/._manifest.json", "textures/")));

        // Only an exact file name counts
        assertRejected(zip(dir, "dotfile.zip", "._manifest.json"));
        // A manifest more than one folder deep is not searched for
        assertRejected(zip(dir, "deep.zip", "a/MyPack/manifest.json"));
        // A manifest in a folder only counts if that folder is the only top-level one
        assertRejected(zip(dir, "two_folders.zip", "MyPack/manifest.json", "__MACOSX/MyPack/._manifest.json"));
    }

    @Test
    public void testBackslashSeparators(@TempDir Path dir) throws IOException {
        GeyserImpl geyser = mock(GeyserImpl.class);
        GeyserLogger logger = mock(GeyserLogger.class);
        when(geyser.getLogger()).thenReturn(logger);
        try (var ignored = mockStatic(GeyserImpl.class)) {
            when(GeyserImpl.getInstance()).thenReturn(geyser);

            // Zips written with \ separators are read like /, with a warning to re-zip them
            assertEquals("a4f8d1c2-0b6e-4c55-9d3a-7e2f1b8c9d01", readUuid(zip(dir, "folder.zip", "MyPack\\manifest.json", "MyPack\\textures\\stone.png")));
            assertEquals("a4f8d1c2-0b6e-4c55-9d3a-7e2f1b8c9d01", readUuid(zip(dir, "root.zip", "manifest.json", "textures\\stone.png")));
            verify(logger, times(2)).warning(contains("backslashes"));

            assertRejected(zip(dir, "deep.zip", "a\\MyPack\\manifest.json"));
            assertRejected(zip(dir, "two_folders.zip", "MyPack\\manifest.json", "Other/file.png"));
        }
    }

    private void assertRejected(Path path) {
        // The loader's error message needs a locale, which unit tests don't load
        try (var ignored = mockStatic(GeyserLocale.class)) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ResourcePackLoader.readPack(path));
            assertTrue(e.getCause().getMessage().contains("does not contain a manifest.json or pack_manifest.json"), e.getCause().getMessage());
        }
    }

    private String readUuid(Path path) {
        return ResourcePackLoader.readPack(path).build().manifest().header().uuid().toString();
    }

    /**
     * Writes a zip with the given entries. Entries named manifest.json or pack_manifest.json get a valid manifest,
     * entries ending in / are folders, and all others get junk bytes like macOS metadata files.
     */
    private Path zip(Path dir, String zipName, String... entries) throws IOException {
        String manifest = """
            {"format_version": 2, "header": {"name": "test", "description": "", "uuid": "a4f8d1c2-0b6e-4c55-9d3a-7e2f1b8c9d01", "version": [1, 0, 0], "min_engine_version": [1, 21, 0]},
             "modules": [{"type": "resources", "uuid": "5b0e3f7a-2c1d-4e8f-a6b9-3d4c5e6f7a80", "version": [1, 0, 0]}]}
            """;
        Path path = dir.resolve(zipName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                String fileName = entry.substring(Math.max(entry.lastIndexOf('/'), entry.lastIndexOf('\\')) + 1);
                if (fileName.equals("manifest.json") || fileName.equals("pack_manifest.json")) {
                    zip.write(manifest.getBytes(StandardCharsets.UTF_8));
                } else if (!entry.endsWith("/")) {
                    zip.write(new byte[] {0, 5, 22, 7, 0, 2, 0, 0, 'M', 'a', 'c'});
                }
                zip.closeEntry();
            }
        }
        return path;
    }

    private Path getResource(String name) throws URISyntaxException {
        URL url = Objects.requireNonNull(getClass().getClassLoader().getResource(name), "No resource for name: " + name);
        return Path.of(url.toURI());
    }
}
