/*
 * Copyright (c) 2027 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package libraryTests.fat;

import java.util.Arrays;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;


/**
 * FAT12 whose sector size is not always 512.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2027-01-01 nsano initial version <br>
 */
class FatSectorSizeTest {

    static final int RESERVED = 1, FATS = 2, FAT_SECTORS = 3, ROOT_ENTRIES = 192, TOTAL = 400;

    record TestBootSector(int getBytesPerSector) implements BootSector {
        @Override public int getFatCount() { return FATS; }
        @Override public byte getActiveFat() { return 0; }
        @Override public long getFatSize() { return FAT_SECTORS; }
        @Override public FatType getFatVariant() { return FatType.Fat12; }
        @Override public String getOemName() { return "TEST"; }
        @Override public int getReservedSectorCount() { return RESERVED; }
        @Override public int getSectorsPerCluster() { return 1; }
        @Override public long getTotalSectors() { return TOTAL; }
        @Override public String getVolumeLabel() { return ""; }
        @Override public int getMaxRootDirectoryEntries() { return ROOT_ENTRIES; }
        @Override public long getRootDirectoryCluster() { return 0; }
        @Override public int getFatSize16() { return FAT_SECTORS; }
    }

    static FatFileSystem open(Stream stream, int bps) {
        return new FatFileSystem(stream, new TestBootSector(bps), Ownership.None, new FileSystemParameters());
    }

    static byte[] random(int length) {
        byte[] data = new byte[length];
        new Random(length).nextBytes(data);
        return data;
    }

    @ParameterizedTest
    @ValueSource(ints = {256, 512, 1024, 2048})
    void test(int bps) throws Exception {
        byte[] image = new byte[TOTAL * bps];
        int fat = RESERVED * bps, root = fat + FATS * FAT_SECTORS * bps, data = root + (ROOT_ENTRIES * 32 + bps - 1) / bps * bps;

        // "A.BIN" at clusters 2 -> 5 -> 4, written by hand
        byte[] a = random(bps * 2 + 10);
        int[] chain = {2, 5, 4, 0xfff};
        for (int i = 0; i < 3; i++) {
            int p = chain[i] * 3 / 2, next = chain[i + 1];
            for (int f = 0; f < FATS; f++) {
                int q = fat + f * FAT_SECTORS * bps + p;
                int v = (image[q] & 0xff) | (image[q + 1] & 0xff) << 8;
                v |= (chain[i] & 1) != 0 ? next << 4 : next;
                image[q] = (byte) v;
                image[q + 1] = (byte) (v >> 8);
            }
            System.arraycopy(a, i * bps, image, data + (chain[i] - 2) * bps, Math.min(bps, a.length - i * bps));
        }
        // the first two entries are reserved
        for (int f = 0; f < FATS; f++) {
            image[fat + f * FAT_SECTORS * bps] = (byte) 0xfe;
            image[fat + f * FAT_SECTORS * bps + 1] = (byte) 0xff;
            image[fat + f * FAT_SECTORS * bps + 2] = (byte) 0xff;
        }
        System.arraycopy("A       BIN".getBytes(), 0, image, root, 11);
        image[root + 11] = 0x20;
        image[root + 26] = 2;
        image[root + 28] = (byte) a.length;
        image[root + 29] = (byte) (a.length >> 8);

        MemoryStream stream = new MemoryStream(image);
        byte[] b = random(bps * 250); // uses almost all of the FAT
        try (FatFileSystem fs = open(stream, bps)) {
            try (Stream s = fs.openFile("A.BIN", FileMode.Open, FileAccess.Read)) {
                assertArrayEquals(a, StreamUtilities.readExact(s, (int) s.getLength()));
            }
            try (Stream s = fs.openFile("B.BIN", FileMode.Create, FileAccess.ReadWrite)) {
                s.write(b, 0, b.length);
            }
        }

        // what was written is readable after reopening, and both FATs are same
        try (FatFileSystem fs = open(stream, bps)) {
            assertEquals(2, fs.getFiles("").size());
            try (Stream s = fs.openFile("B.BIN", FileMode.Open, FileAccess.Read)) {
                assertArrayEquals(b, StreamUtilities.readExact(s, (int) s.getLength()));
            }
            try (Stream s = fs.openFile("A.BIN", FileMode.Open, FileAccess.Read)) {
                assertArrayEquals(a, StreamUtilities.readExact(s, (int) s.getLength()));
            }
        }
        byte[] fats = new byte[FATS * FAT_SECTORS * bps];
        stream.position(fat);
        assertEquals(fats.length, stream.read(fats, 0, fats.length));
        assertArrayEquals(Arrays.copyOf(fats, fats.length / 2), Arrays.copyOfRange(fats, fats.length / 2, fats.length));
    }
}
