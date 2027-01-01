/*
 * Copyright (c) 2027 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.emu;

import java.util.Arrays;
import java.util.List;

import discUtils.core.ChsAddress;
import discUtils.core.Geometry;
import discUtils.streams.SparseStream;
import discUtils.streams.StreamExtent;
import dotnet4j.io.SeekOrigin;
import vavi.emu.disk.Sector;


/**
 * The contents of a NOT solid disk image. (read only)
 * <p>
 * Images like "d88" hold extra information between sectors, so a position on the disk
 * can not be converted to a position in the image by adding a header size.
 * This class converts a position into a logical sector number, then locates the sector by CHS.
 * </p>
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2027-01-01 nsano initial version <br>
 * @see DiskStream for solid disk images
 */
public class SectorDiskStream extends SparseStream {

    private final vavi.emu.disk.Disk disk;

    private final Geometry geometry;

    private final int sectorSize;

    private long position;

    private boolean isDisposed;

    /** @param disk sectors must be loaded already, see {@link vavi.emu.disk.Disk#postRead} */
    public SectorDiskStream(vavi.emu.disk.Disk disk) {
        this.disk = disk;
        vavi.emu.disk.Geometry g = disk.getGeometry();
        this.sectorSize = disk.getSectorSize();
        this.geometry = new Geometry(g.cylinders, g.heads, g.sectors, sectorSize);
    }

    /** @return null when the sector does not exist */
    private byte[] getSector(long lba) {
        ChsAddress chs = geometry.toChsAddress(lba);
        Sector sector = disk.getSector(chs.getHead(), chs.getCylinder(), chs.getSector() - 1);
        return sector.notPresent ? null : sector.data;
    }

    /** reads up to the end of the disk or just before a sector which does not exist */
    @Override public int read(byte[] buffer, int offset, int count) {
        checkDisposed();
        int length = (int) Math.min(count, Math.max(0, getLength() - position));
        int done = 0;
        while (done < length) {
            long lba = position / sectorSize;
            byte[] sector = getSector(lba);
            if (sector == null) {
                if (done > 0) {
                    break;
                }
                throw new dotnet4j.io.IOException("no such sector: " + lba);
            }
            int start = (int) (position % sectorSize);
            int l = Math.min(sectorSize - start, length - done);
            // a track may have smaller sectors than others, the rest is filled by zero
            int available = Math.max(0, Math.min(l, sector.length - start));
            if (available > 0) {
                System.arraycopy(sector, start, buffer, offset + done, available);
            }
            Arrays.fill(buffer, offset + done + available, offset + done + l, (byte) 0);
            done += l;
            position += l;
        }
        return done;
    }

    @Override public boolean canRead() {
        checkDisposed();
        return true;
    }

    @Override public boolean canSeek() {
        checkDisposed();
        return true;
    }

    @Override public boolean canWrite() {
        checkDisposed();
        return false;
    }

    @Override public List<StreamExtent> getExtents() {
        return List.of(new StreamExtent(0, getLength()));
    }

    /** the length as a disk, not as an image file */
    @Override public long getLength() {
        checkDisposed();
        return geometry.getTotalSectorsLong() * sectorSize;
    }

    @Override public long position() {
        checkDisposed();
        return position;
    }

    @Override public void position(long value) {
        checkDisposed();
        if (value < 0) {
            throw new dotnet4j.io.IOException("Attempt to move before beginning of disk");
        }
        position = value;
    }

    @Override public long seek(long offset, SeekOrigin origin) {
        position(switch (origin) {
            case Begin -> offset;
            case Current -> position + offset;
            case End -> getLength() + offset;
        });
        return position;
    }

    @Override public void flush() {
        checkDisposed();
    }

    @Override public void setLength(long value) {
        throw new UnsupportedOperationException();
    }

    @Override public void write(byte[] buffer, int offset, int count) {
        throw new UnsupportedOperationException();
    }

    @Override public void close() {
        isDisposed = true;
    }

    private void checkDisposed() {
        if (isDisposed) {
            throw new dotnet4j.io.IOException("SectorDiskStream: Attempt to use disposed stream");
        }
    }
}
