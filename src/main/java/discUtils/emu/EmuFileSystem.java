/*
 * Copyright (c) 2025 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.emu;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import discUtils.core.DiscFileSystem;
import discUtils.core.DiscFileSystemOptions;
import discUtils.core.FileSystemParameters;
import discUtils.core.internal.Utilities;
import discUtils.fat.FatAttributes;
import discUtils.streams.SparseStream;
import discUtils.streams.util.Ownership;
import dotnet4j.io.FileAccess;
import dotnet4j.io.FileMode;
import dotnet4j.io.MemoryStream;
import dotnet4j.io.Stream;
import vavi.emu.disk.FileEntry;
import vavi.emu.disk.FolderEntry;
import vavi.emu.disk.LogicalDisk;


/**
 * The file system vavi-nio-file-emu detected. (read only)
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2025-12-16 nsano initial version <br>
 */
public class EmuFileSystem extends DiscFileSystem {

    private static final Logger logger = System.getLogger(EmuFileSystem.class.getName());

    private static final String FS = File.separator;

    private final LogicalDisk logicalDisk;

    public EmuFileSystem(Stream stream, LogicalDisk logicalDisk, Ownership ownership, FileSystemParameters parameters) {
        super(new DiscFileSystemOptions());
        this.logicalDisk = logicalDisk;
    }

    private static boolean isRootPath(String path) {
        return (path == null || path.isEmpty()) || path.equals(FS);
    }

    /** @return null when not found */
    private FileEntry findEntry(String path) throws IOException {
        FileEntry current = logicalDisk.getRoot();
        if (isRootPath(path)) {
            return current;
        }

        for (String name : Arrays.stream(path.split(Pattern.quote(FS))).filter(e -> !e.isEmpty()).toList()) {
            if (!(current instanceof FolderEntry folder)) {
                return null;
            }
            current = folder.entries().stream().filter(fe -> fe.getName().equals(name)).findFirst().orElse(null);
        }
        return current;
    }

    private FileEntry getEntry(String path) throws IOException {
        FileEntry entry = findEntry(path);
        if (entry == null) {
            throw new FileNotFoundException("No such file " + path);
        }
        return entry;
    }

    /**
     * Collects paths of entries in a directory.
     *
     * @param pattern null for all
     */
    private void search(List<String> results, String path, Pattern pattern, boolean recursive, boolean dirs, boolean files) throws IOException {
        if (!(getEntry(path) instanceof FolderEntry folder)) {
            throw new FileNotFoundException("No such directory " + path);
        }

        for (FileEntry entry : folder.entries()) {
            String name = entry.getName();
            if (name.equals(".") || name.equals("..")) { // itself and the parent, a directory of FAT has
                continue;
            }
            String entryPath = Utilities.combinePaths(path, name);
            // a pattern always has ".", see Utilities#convertWildcardsToRegEx
            boolean matches = pattern == null || pattern.matcher(name.contains(".") ? name : name + ".").matches();
            if (matches && (entry.isDirectory() ? dirs : files)) {
                results.add(entryPath);
            }
            if (recursive && entry.isDirectory()) {
                search(results, entryPath, pattern, true, dirs, files);
            }
        }
    }

    private List<String> search(String path, String searchPattern, String searchOption, boolean dirs, boolean files) throws IOException {
logger.log(Level.TRACE, "path: " + path);
        List<String> results = new ArrayList<>();
        Pattern pattern = searchPattern == null ? null : Utilities.convertWildcardsToRegEx(searchPattern);
        search(results, path, pattern, "AllDirectories".equalsIgnoreCase(searchOption), dirs, files);
        return results;
    }

    @Override
    public String getFriendlyName() {
        return logicalDisk.imageDescText();
    }

    @Override
    public boolean canWrite() {
        return false;
    }

    @Override
    public void copyFile(String sourceFile, String destinationFile, boolean overwrite) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public void createDirectory(String path) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteDirectory(String path) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteFile(String path) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean directoryExists(String path) throws IOException {
        FileEntry entry = findEntry(path);
        return entry != null && entry.isDirectory();
    }

    @Override
    public boolean fileExists(String path) throws IOException {
        FileEntry entry = findEntry(path);
        return entry != null && !entry.isDirectory();
    }

    @Override
    public List<String> getDirectories(String path, String searchPattern, String searchOption) throws IOException {
        return search(path, searchPattern, searchOption, true, false);
    }

    @Override
    public List<String> getFiles(String path, String searchPattern, String searchOption) throws IOException {
        return search(path, searchPattern, searchOption, false, true);
    }

    @Override
    public List<String> getFileSystemEntries(String path) throws IOException {
        return search(path, null, null, true, true);
    }

    @Override
    public List<String> getFileSystemEntries(String path, String searchPattern) throws IOException {
        return search(path, searchPattern, null, true, true);
    }

    @Override
    public void moveDirectory(String sourceDirectoryName, String destinationDirectoryName) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public void moveFile(String sourceName, String destinationName, boolean overwrite) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public SparseStream openFile(String path, FileMode mode, FileAccess access) throws IOException {
        // "access" is not checked, because the default is "ReadWrite" even for reading
        if (mode != FileMode.Open) {
            throw new UnsupportedOperationException("read only file system: " + mode);
        }
        FileEntry entry = getEntry(path);
        if (entry.isDirectory()) {
            throw new IOException("Attempt to open directory as a file: " + path);
        }

        // LogicalDisk has no random access, so load whole
        try (InputStream is = logicalDisk.getInputStream(entry)) {
            if (is == null) {
                throw new IOException("reading a file is not supported by " + logicalDisk.getClass().getSimpleName());
            }
            return SparseStream.fromStream(new MemoryStream(is.readAllBytes(), false), Ownership.Dispose);
        } catch (RuntimeException e) { // broken chain, missing sector etc.
            throw new IOException("cannot read: " + path, e);
        }
    }

    @Override
    public Map<String, Object> getAttributes(String path) throws IOException {
logger.log(Level.TRACE, "path: " + path);
        return FatAttributes.toMap(getEntry(path).isDirectory() ? EnumSet.of(FatAttributes.Directory) : EnumSet.of(FatAttributes.ReadOnly));
    }

    @Override
    public void setAttributes(String path, Map<String, Object> newValue) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getCreationTimeUtc(String path) throws IOException {
        return 0;
    }

    @Override
    public void setCreationTimeUtc(String path, long newTime) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getLastAccessTimeUtc(String path) throws IOException {
        return 0;
    }

    @Override
    public void setLastAccessTimeUtc(String path, long newTime) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getLastWriteTimeUtc(String path) throws IOException {
        return 0;
    }

    @Override
    public void setLastWriteTimeUtc(String path, long newTime) throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getFileLength(String path) throws IOException {
        return getEntry(path).getSize();
    }

    @Override
    public long getSize() throws IOException {
        return 0;
    }

    @Override
    public long getUsedSpace() throws IOException {
        return 0;
    }

    @Override
    public long getAvailableSpace() throws IOException {
        return 0;
    }
}
