/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.registry.spi;

import discUtils.core.DiscFileSystem;
import discUtils.core.FileSystemInfo;
import discUtils.core.FileSystemParameters;
import discUtils.core.VolumeInfo;
import discUtils.core.vfs.VfsFileSystemFactory;
import discUtils.core.vfs.VfsFileSystemInfo;
import discUtils.registry.RegistryHive;
import discUtils.streams.util.Ownership;
import dotnet4j.io.Stream;


/**
 * Detects registry hives, both Windows NT ("regf") and Windows 9x ("CREG").
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026-12-21 nsano initial version <br>
 * @see RegistryFileSystem
 */
public class FileSystemFactory implements VfsFileSystemFactory {

    @Override
    public FileSystemInfo[] detect(Stream stream, VolumeInfo volume) {
        if (RegistryHive.detect(stream)) {
            return new FileSystemInfo[] {
                    new VfsFileSystemInfo("Registry", RegistryFileSystem.FRIENDLY_NAME, this::open)
            };
        }

        return new FileSystemInfo[0];
    }

    private DiscFileSystem open(Stream stream, VolumeInfo volumeInfo, FileSystemParameters parameters) {
        return new RegistryFileSystem(stream, Ownership.None);
    }
}
