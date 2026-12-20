//
// Copyright (c) 2008-2011, Kenneth Bell
//
// Permission is hereby granted, free of charge, to any person obtaining a
// copy of this software and associated documentation files (the "Software"),
// to deal in the Software without restriction, including without limitation
// the rights to use, copy, modify, merge, publish, distribute, sublicense,
// and/or sell copies of the Software, and to permit persons to whom the
// Software is furnished to do so, subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in
// all copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
// IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
// FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
// AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
// LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
// FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER
// DEALINGS IN THE SOFTWARE.
//

package discUtils.registry;

import java.io.Closeable;

import discUtils.core.internal.LocalFileLocator;
import discUtils.streams.util.Ownership;
import dotnet4j.io.FileAccess;
import dotnet4j.io.FileMode;
import dotnet4j.io.FileShare;
import dotnet4j.io.IOException;
import dotnet4j.io.Stream;


/**
 * A registry hive.
 * <p>
 * Use {@link #open(Stream)} to access an existing hive, the format is
 * determined by its signature.
 *
 * @see RegistryHiveImpl "regf", Windows NT or later, read/write
 * @see RegistryHiveCreg "CREG", Windows 9x, read only
 */
public interface RegistryHive extends Closeable {

    /**
     * Gets the root key in the registry hive.
     */
    RegistryKey getRoot();

    /**
     * Detects if a stream contains a registry hive of any supported format.
     *
     * @param stream The stream to inspect.
     * @return {@code true} if the stream appears to be a registry hive.
     */
    static boolean detect(Stream stream) {
        return RegistryHiveImpl.detect(stream) || RegistryHiveCreg.detect(stream);
    }

    /**
     * Opens an existing registry hive.
     *
     * @param stream The stream containing the registry hive.
     * @return The hive.
     *         The returned object does not assume ownership of the stream.
     */
    static RegistryHive open(Stream stream) {
        return open(stream, Ownership.None);
    }

    /**
     * Opens an existing registry hive.
     *
     * @param stream The stream containing the registry hive.
     * @param ownership Whether the returned object owns the stream.
     * @return The hive.
     * @throws IOException the stream is not a registry hive
     */
    static RegistryHive open(Stream stream, Ownership ownership) {
        if (RegistryHiveImpl.detect(stream)) {
            return new RegistryHiveImpl(stream, ownership);
        }
        if (RegistryHiveCreg.detect(stream)) {
            return new RegistryHiveCreg(stream, ownership);
        }
        throw new IOException("Invalid signature for registry hive");
    }

    /**
     * Creates a new (empty) registry hive.
     *
     * @param stream The stream to contain the new hive.
     * @return The new hive.
     *         The returned object does not assume ownership of the stream.
     */
    static RegistryHive create(Stream stream) {
        return create(stream, Ownership.None);
    }

    /**
     * Creates a new (empty) registry hive.
     *
     * @param stream The stream to contain the new hive.
     * @param ownership Whether the returned object owns the stream.
     * @return The new hive.
     */
    static RegistryHive create(Stream stream, Ownership ownership) {
        return RegistryHiveImpl.create(stream, ownership);
    }

    /**
     * Creates a new (empty) registry hive.
     *
     * @param path The file to create the new hive in.
     * @return The new hive.
     */
    static RegistryHive create(String path) {
        LocalFileLocator locator = new LocalFileLocator("");
        return create(locator.open(path, FileMode.Create, FileAccess.ReadWrite, FileShare.None), Ownership.Dispose);
    }
}
