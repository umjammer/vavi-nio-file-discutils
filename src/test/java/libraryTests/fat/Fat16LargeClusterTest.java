/*
 * Copyright (c) 2027 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package libraryTests.fat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import discUtils.core.FileSystemParameters;
import discUtils.fat.BootSector;
import discUtils.fat.FatFileSystem;
import discUtils.fat.FatType;
import discUtils.streams.util.Ownership;
import discUtils.streams.util.StreamUtilities;
import dotnet4j.io.FileAccess;
import dotnet4j.io.FileMode;
import dotnet4j.io.MemoryStream;
import dotnet4j.io.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;


/**
 * FAT16 cluster numbers are unsigned.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2027-01-01 nsano initial version <br>
 */
class Fat16LargeClusterTest {

    static final int BPS = 512, FAT_SECTORS = 160, ROOT_ENTRIES = 16, CLUSTERS = 40000;
    static final int ROOT = (1 + FAT_SECTORS) * BPS, DATA = ROOT + BPS;

    static final BootSector bootSector = new BootSector() {
        @Override public int getFatCount() { return 1; }
        @Override public byte getActiveFat() { return 0; }
        @Override public int getBytesPerSector() { return BPS; }
        @Override public long getFatSize() { return FAT_SECTORS; }
        @Override public FatType getFatVariant() { return FatType.Fat16; }
        @Override public String getOemName() { return "TEST"; }
        @Override public int getReservedSectorCount() { return 1; }
        @Override public int getSectorsPerCluster() { return 1; }
        @Override public long getTotalSectors() { return DATA / BPS + CLUSTERS; }
        @Override public String getVolumeLabel() { return ""; }
        @Override public int getMaxRootDirectoryEntries() { return ROOT_ENTRIES; }
        @Override public long getRootDirectoryCluster() { return 0; }
        @Override public int getFatSize16() { return FAT_SECTORS; }
    };

    /** puts a file by hand */
    static byte[] put(ByteBuffer image, int index, String name, int... clusters) {
        byte[] contents = new byte[clusters.length * BPS - 10];
        new Random(index).nextBytes(contents);
        for (int i = 0; i < clusters.length; i++) {
            image.putShort(BPS + clusters[i] * 2, (short) (i + 1 < clusters.length ? clusters[i + 1] : 0xffff));
            image.put(DATA + (clusters[i] - 2) * BPS, contents, i * BPS, Math.min(BPS, contents.length - i * BPS));
        }
        int entry = ROOT + index * 32;
        image.put(entry, name.getBytes());
        image.put(entry + 11, (byte) 0x20);
        image.putShort(entry + 26, (short) clusters[0]);
        image.putInt(entry + 28, contents.length);
        return contents;
    }

    @Test
    void test() throws Exception {
        ByteBuffer image = ByteBuffer.allocate(DATA + CLUSTERS * BPS).order(ByteOrder.LITTLE_ENDIAN);
        byte[] next = put(image, 0, "NEXT    BIN", 0x7ffe, 0x7fff, 0x8000, 0x9000); // crosses the boundary
        byte[] first = put(image, 1, "FIRST   BIN", 0x8001, 0x8002); // starts over the boundary

        try (FatFileSystem fs = new FatFileSystem(new MemoryStream(image.array()), bootSector, Ownership.None, new FileSystemParameters())) {
            try (Stream s = fs.openFile("NEXT.BIN", FileMode.Open, FileAccess.Read)) {
                assertArrayEquals(next, StreamUtilities.readExact(s, (int) s.getLength()));
            }
            try (Stream s = fs.openFile("FIRST.BIN", FileMode.Open, FileAccess.Read)) {
                assertArrayEquals(first, StreamUtilities.readExact(s, (int) s.getLength()));
            }
        }
    }
}
