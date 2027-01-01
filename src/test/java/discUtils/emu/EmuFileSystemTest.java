/*
 * Copyright (c) 2027 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.emu;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.util.List;

import discUtils.core.DiscFileSystem;
import discUtils.core.FileSystemParameters;
import discUtils.streams.util.Ownership;
import discUtils.streams.util.StreamUtilities;
import dotnet4j.io.FileMode;
import dotnet4j.io.Stream;
import org.junit.jupiter.api.Test;
import vavi.emu.disk.FileEntry;
import vavi.emu.disk.FolderEntry;
import vavi.emu.disk.LogicalDisk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * EmuFileSystemTest.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2027-01-01 nsano initial version <br>
 */
class EmuFileSystemTest {

    record TestFile(String getName, byte[] contents) implements FileEntry {
        @Override public boolean isDirectory() { return false; }
        @Override public long getSize() { return contents.length; }
    }

    record TestFolder(String getName, List<FileEntry> entries) implements FolderEntry {
        @Override public boolean isDirectory() { return true; }
        @Override public long getSize() { return 0; }
    }

    static class TestDisk implements LogicalDisk {
        @Override public int weight() { return 0; }
        @Override public void setDiskIO(DiskIO disk) { }
        @Override public void read(SeekableByteChannel sbc) { }
        @Override public String imageDescText() { return "test"; }
        @Override public FolderEntry getRoot() {
            return new TestFolder("", List.of(
                    new TestFile("noext", new byte[] {1, 2, 3}),
                    new TestFile("bad.bin", new byte[1]),
                    new TestFolder("dir", List.of(new TestFolder(".", List.of()), new TestFolder("..", List.of()), new TestFile("b.txt", "hello".getBytes())))));
        }
        @Override public InputStream getInputStream(FileEntry entry) {
            if (entry.getName().startsWith("bad")) {
                throw new IndexOutOfBoundsException("broken chain");
            }
            return new ByteArrayInputStream(((TestFile) entry).contents());
        }
    }

    final DiscFileSystem fs = new EmuFileSystem(null, new TestDisk(), Ownership.None, new FileSystemParameters());

    @Test
    void list() throws Exception {
        assertEquals(List.of("noext", "bad.bin"), fs.getFiles(""));
        assertEquals(List.of("dir"), fs.getDirectories(""));
        assertEquals(List.of("dir/b.txt"), fs.getFiles("dir"));
        assertEquals(List.of("dir/b.txt"), fs.getFiles("", "*.txt", "AllDirectories"));
        assertEquals(List.of("noext", "bad.bin", "dir"), fs.getFileSystemEntries(""));
        assertThrows(FileNotFoundException.class, () -> fs.getFiles("nothing"));

        assertTrue(fs.fileExists("dir/b.txt"));
        assertFalse(fs.fileExists("dir"));
        assertTrue(fs.directoryExists("dir"));
        assertFalse(fs.exists("noext/b.txt"));
        assertEquals(5, fs.getFileLength("dir/b.txt"));
        assertTrue(fs.getAttributes("dir").containsKey("Directory"));
        assertFalse(fs.getAttributes("noext").containsKey("Directory"));
        assertThrows(FileNotFoundException.class, () -> fs.getAttributes("nothing"));
    }

    @Test
    void open() throws Exception {
        try (Stream s = fs.openFile("dir/b.txt", FileMode.Open)) {
            assertFalse(s.canWrite());
            assertArrayEquals("hello".getBytes(), StreamUtilities.readExact(s, (int) s.getLength()));
        }
        assertThrows(IOException.class, () -> fs.openFile("bad.bin", FileMode.Open));
        assertThrows(IOException.class, () -> fs.openFile("dir", FileMode.Open));
        assertThrows(FileNotFoundException.class, () -> fs.openFile("nothing", FileMode.Open));
        assertThrows(UnsupportedOperationException.class, () -> fs.openFile("new", FileMode.Create));
    }
}
