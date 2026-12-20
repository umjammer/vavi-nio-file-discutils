/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.registry;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;

import discUtils.streams.util.Ownership;
import dotnet4j.io.Stream;
import vavi.util.win32.registry.Registry;


/**
 * A Windows 9x registry hive (user.dat, system.dat), read only.
 * <p>
 * Wraps {@link Registry} of vavi-apps-registryviewer. Note that the signature
 * of this format is "CREG", "regf" hives are handled by {@link RegistryHiveImpl}.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026-12-21 nsano initial version <br>
 */
public final class RegistryHiveCreg implements RegistryHive {

    private final Stream stream;

    private final Ownership ownsStream;

    private final Registry registry;

    /**
     * @param stream The stream containing the registry hive.
     *            The created object does not assume ownership of the stream.
     */
    public RegistryHiveCreg(Stream stream) {
        this(stream, Ownership.None);
    }

    /**
     * @param stream The stream containing the registry hive.
     * @param ownership Whether the new object assumes ownership of the stream.
     */
    public RegistryHiveCreg(Stream stream, Ownership ownership) {
        this.stream = stream;
        this.ownsStream = ownership;

        stream.position(0);
        try {
            registry = new Registry(new StreamChannel(stream));
        } catch (IOException e) {
            throw new dotnet4j.io.IOException(e);
        }
    }

    /**
     * Detects if a stream contains a "CREG" registry hive.
     *
     * @param stream The stream to inspect.
     * @return {@code true} if the stream starts with the "CREG" signature.
     */
    public static boolean detect(Stream stream) {
        return RegistryHiveImpl.hasSignature(stream, "CREG");
    }

    Registry getRegistry() {
        return registry;
    }

    @Override
    public RegistryKeyCreg getRoot() {
        return new RegistryKeyCreg(this, null, registry.getRoot());
    }

    @Override
    public void close() throws IOException {
        if (ownsStream == Ownership.Dispose) {
            stream.close();
        }
    }

    /** Adapts a {@link Stream} to what {@link Registry} reads from. */
    private static final class StreamChannel implements SeekableByteChannel {

        private final Stream stream;

        private boolean open = true;

        StreamChannel(Stream stream) {
            this.stream = stream;
        }

        private void ensureOpen() throws IOException {
            if (!open) {
                throw new ClosedChannelException();
            }
        }

        @Override
        public int read(ByteBuffer dst) throws IOException {
            ensureOpen();
            if (!dst.hasRemaining()) {
                return 0;
            }
            byte[] buffer = new byte[dst.remaining()];
            int r = stream.read(buffer, 0, buffer.length);
            if (r <= 0) {
                return -1; // 0 means the end of the stream in C#
            }
            dst.put(buffer, 0, r);
            return r;
        }

        @Override
        public int write(ByteBuffer src) {
            throw new NonWritableChannelException();
        }

        @Override
        public long position() throws IOException {
            ensureOpen();
            return stream.position();
        }

        @Override
        public SeekableByteChannel position(long newPosition) throws IOException {
            ensureOpen();
            stream.position(newPosition);
            return this;
        }

        @Override
        public long size() throws IOException {
            ensureOpen();
            return stream.getLength();
        }

        @Override
        public SeekableByteChannel truncate(long size) {
            throw new NonWritableChannelException();
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }
}
