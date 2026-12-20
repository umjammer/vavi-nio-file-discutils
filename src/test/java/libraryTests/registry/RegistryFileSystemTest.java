/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package libraryTests.registry;

import java.io.File;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import discUtils.core.DiscFileSystem;
import discUtils.core.FileSystemInfo;
import discUtils.core.FileSystemManager;
import discUtils.core.FileSystemParameters;
import discUtils.registry.RegistryHive;
import discUtils.registry.RegistryHiveCreg;
import discUtils.registry.RegistryKey;
import discUtils.registry.RegistryValueType;
import discUtils.registry.spi.RegistryFileSystem;
import dotnet4j.io.FileAccess;
import dotnet4j.io.FileMode;
import dotnet4j.io.FileStream;
import dotnet4j.io.IOException;
import dotnet4j.io.MemoryStream;
import dotnet4j.io.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vavi.nio.file.du.DuFileSystemProvider;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * Registry hives as a file system, and the "CREG" (Windows 9x) hive.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 */
class RegistryFileSystemTest {

    static final String FS = File.separator;

    static final String WIN95 = "../../vavi/vavi-apps-registryviewer/src/test/resources/user.dat";
    static final String WIN10 = "src/test/resources/ntuser.dat";

    static DiscFileSystem detectAndOpen(Stream stream) {
        List<FileSystemInfo> infos = FileSystemManager.detectFileSystems(stream);
        assertEquals(List.of("Registry"), infos.stream().map(FileSystemInfo::getName).toList());
        return infos.get(0).open(stream, new FileSystemParameters());
    }

    static byte[] read(DiscFileSystem fs, String path) throws Exception {
        try (Stream s = fs.openFile(path, FileMode.Open)) {
            byte[] buffer = new byte[(int) s.getLength()];
            assertEquals(buffer.length, s.read(buffer, 0, buffer.length));
            return buffer;
        }
    }

    /** @return number of keys, root excluded */
    static int compare(DiscFileSystem fs, String path, RegistryKey key) throws Exception {
        assertEquals(key.getSubKeyCount(), fs.getDirectories(path).size(), path);
        assertEquals(key.getValueCount(), fs.getFiles(path).size(), path);
        int count = 0;
        for (RegistryKey child : key.getSubKeys()) {
            String name = child.getName().substring(child.getName().lastIndexOf(FS) + 1);
            count += 1 + compare(fs, path + FS + name, child);
        }
        return count;
    }

    @Test
    @DisplayName("win95: keys and values")
    void creg() throws Exception {
        try (Stream stream = new FileStream(WIN95, FileMode.Open, FileAccess.Read);
             RegistryHive hive = RegistryHive.open(stream)) {
            assertInstanceOf(RegistryHiveCreg.class, hive);
            RegistryKey root = hive.getRoot();
            assertNull(root.getParent());

            RegistryKey desktop = root.openSubKey(".default" + FS + "control panel" + FS + "desktop");
            assertEquals(".Default" + FS + "Control Panel" + FS + "desktop", desktop.getName());
            assertEquals(".Default" + FS + "Control Panel", desktop.getParent().getName());
            assertFalse(desktop.getValueNames().isEmpty());
            for (String name : desktop.getValueNames()) {
                if (desktop.getValueType(name) == RegistryValueType.String) {
                    assertEquals(new String(desktop.getValueData(name), StandardCharsets.US_ASCII), desktop.getValue(name));
                }
            }

            assertNull(root.openSubKey("no such key"));
            assertNull(desktop.getValue("no such value"));
            assertEquals("x", desktop.getValue("no such value", "x"));
            assertThrows(UnsupportedOperationException.class, () -> root.createSubKey("new"));
            assertThrows(UnsupportedOperationException.class, () -> desktop.setValue("new", "x"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {WIN95, WIN10})
    @DisplayName("every key and value is reachable via the detected file system")
    void detect(String file) throws Exception {
        try (Stream stream = new FileStream(file, FileMode.Open, FileAccess.Read);
             DiscFileSystem fs = detectAndOpen(stream)) {
            int count = compare(fs, "", RegistryHive.open(stream).getRoot());
            assertTrue(count > 100, "keys: " + count);
            assertEquals(count, fs.getDirectories("", "*.*", "AllDirectories").size());
            for (String path : fs.getFiles("", "*.*", "AllDirectories")) {
                assertEquals(fs.getFileLength(path), read(fs, path).length, path);
            }
        }
    }

    @Test
    @DisplayName("names which are not usable as a file name")
    void names() throws Exception {
        MemoryStream stream = new MemoryStream();
        RegistryHive hive = RegistryHive.create(stream);
        hive.getRoot().createSubKey("Same");
        hive.getRoot().setValue("same", new byte[] {1, 2, 3});
        hive.getRoot().setValue("C:\\a/b", new byte[] {4});

        DiscFileSystem fs = new RegistryFileSystem(stream, discUtils.streams.util.Ownership.None);
        assertEquals(List.of("Same"), fs.getDirectories(""));
        assertEquals(List.of("C:%5Ca%2Fb", "same~1"), fs.getFiles(""));
        assertArrayEquals(new byte[] {1, 2, 3}, read(fs, "same~1"));
        assertArrayEquals(new byte[] {4}, read(fs, "C:%5Ca%2Fb"));
        assertTrue(fs.directoryExists("SAME"));
        assertFalse(fs.exists("none"));
        assertThrows(UnsupportedOperationException.class, () -> fs.createDirectory("new"));
    }

    @Test
    void notHive() {
        assertThrows(IOException.class, () -> RegistryHive.open(new MemoryStream(new byte[4096])));
    }

    @ParameterizedTest
    @ValueSource(strings = {WIN95, WIN10})
    @DisplayName("jsr-203")
    void nio(String file) throws Exception {
        URI uri = DuFileSystemProvider.createURI(Paths.get(file).toRealPath().toString());
        try (FileSystem fs = new DuFileSystemProvider().newFileSystem(uri, Map.of("forceType", "RAW"))) {
            Path root = fs.getRootDirectories().iterator().next();
            int files = 0;
            try (java.util.stream.Stream<Path> walk = Files.walk(root)) {
                for (Path path : walk.filter(Files::isRegularFile).toList()) {
                    assertEquals(Files.size(path), Files.readAllBytes(path).length, path.toString());
                    files++;
                }
            }
            assertTrue(files > 100, "files: " + files);
        }
    }
}
