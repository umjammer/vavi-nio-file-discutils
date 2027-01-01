/*
 * Copyright (c) 2027 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.emu;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import discUtils.streams.SparseStream;
import discUtils.streams.util.StreamUtilities;
import dotnet4j.io.FileAccess;
import dotnet4j.io.SeekOrigin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;


/**
 * SectorDiskStreamTest. uses a generated d88.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2027-01-01 nsano initial version <br>
 */
class SectorDiskStreamTest {

    static final int CYLINDERS = 40, HEADS = 2, SECTORS = 16, BPS = 256;
    static final int TOTAL = CYLINDERS * HEADS * SECTORS;
    static final int D88_HEADER = 688, D88_SECTOR_HEADER = 16;

    @TempDir
    Path dir;

    /** contents as a disk, every sector is different from others */
    static byte[] contents() {
        ByteBuffer bb = ByteBuffer.allocate(TOTAL * BPS);
        for (int i = 0; i < bb.capacity() / 4; i++) {
            bb.putInt(i);
        }
        return bb.array();
    }

    /** @param lacksLast the last sector is not recorded */
    SparseStream open(byte[] contents, boolean lacksLast) throws IOException {
        int recorded = lacksLast ? TOTAL - 1 : TOTAL;
        int size = D88_HEADER + recorded * (D88_SECTOR_HEADER + BPS);
        ByteBuffer bb = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(28, size);
        bb.position(D88_HEADER);
        for (int lba = 0; lba < recorded; lba++) {
            int track = lba / SECTORS;
            if (lba % SECTORS == 0) {
                bb.putInt(32 + track * 4, bb.position());
            }
            bb.put((byte) (track / HEADS)).put((byte) (track % HEADS)).put((byte) (lba % SECTORS + 1)).put((byte) 1); // C, H, R, N
            bb.putShort((short) Math.min(SECTORS, recorded - track * SECTORS)).put(new byte[8]).putShort((short) BPS);
            bb.put(contents, lba * BPS, BPS);
        }
        Path path = Files.write(dir.resolve("test.d88"), bb.array());
        Disk disk = new Disk(path.toString(), FileAccess.Read);
        assertEquals(contents.length, disk.getCapacity());
        return assertInstanceOf(SectorDiskStream.class, disk.getContent());
    }

    @Test
    @DisplayName("not solid disk is read as if it were solid")
    void read() throws Exception {
        byte[] contents = contents();
        SparseStream stream = open(contents, false);
        assertEquals(contents.length, stream.getLength());

        // whole, over sectors, tracks, heads and cylinders
        assertArrayEquals(contents, StreamUtilities.readExact(stream, contents.length));
        assertEquals(contents.length, stream.position());
        assertEquals(0, stream.read(new byte[1], 0, 1));

        // not aligned, over a track, sequentially
        int offset = SECTORS * BPS - 100;
        stream.position(offset);
        assertArrayEquals(Arrays.copyOfRange(contents, offset, offset + 1000), StreamUtilities.readExact(stream, 1000));
        assertArrayEquals(Arrays.copyOfRange(contents, offset + 1000, offset + 1010), StreamUtilities.readExact(stream, 10));
    }

    @Test
    void seek() throws Exception {
        byte[] contents = contents();
        SparseStream stream = open(contents, false);
        assertEquals(5000, stream.seek(5000, SeekOrigin.Begin));
        assertEquals(6000, stream.seek(1000, SeekOrigin.Current));
        assertEquals(contents.length - 10, stream.seek(-10, SeekOrigin.End));
        assertArrayEquals(Arrays.copyOfRange(contents, contents.length - 10, contents.length), StreamUtilities.readExact(stream, 10));
        assertThrows(dotnet4j.io.IOException.class, () -> stream.seek(-1, SeekOrigin.Begin));
    }

    @Test
    @DisplayName("stops before a sector which does not exist, reading it is an error")
    void missing() throws Exception {
        byte[] contents = contents();
        SparseStream stream = open(contents, true);
        int last = contents.length - BPS;
        stream.position(last - 10);
        byte[] buffer = new byte[20];
        assertEquals(10, stream.read(buffer, 0, 20));
        assertArrayEquals(Arrays.copyOfRange(contents, last - 10, last), Arrays.copyOf(buffer, 10));
        assertThrows(dotnet4j.io.IOException.class, () -> stream.read(buffer, 0, 20));
    }
}
