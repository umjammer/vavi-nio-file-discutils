/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.registry.spi;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import discUtils.core.DiscFileSystemOptions;
import discUtils.core.ReadOnlyDiscFileSystem;
import discUtils.core.coreCompat.FileAttributes;
import discUtils.core.internal.Utilities;
import discUtils.registry.RegistryHive;
import discUtils.registry.RegistryKey;
import discUtils.streams.SparseStream;
import discUtils.streams.util.Ownership;
import dotnet4j.io.FileAccess;
import dotnet4j.io.FileMode;
import dotnet4j.io.FileNotFoundException;
import dotnet4j.io.MemoryStream;
import dotnet4j.io.Stream;


/**
 * Read only view of a registry hive as a file system.
 * <p>
 * Keys are directories, values are files which contain the raw value data.
 * Lookup is case-insensitive as the registry is. Names are modified only when
 * they are not usable as a file name:
 * <ul>
 * <li>the unnamed (default) value is {@value #DEFAULT_VALUE_NAME}</li>
 * <li>{@code /}, {@code \} and control characters are percent-encoded</li>
 * <li>{@code ~1}, {@code ~2} ... is appended when a name is already used in
 *     the same key, e.g. by a sub key and a value</li>
 * </ul>
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026-12-21 nsano initial version <br>
 */
public class RegistryFileSystem extends ReadOnlyDiscFileSystem {

    static final String FRIENDLY_NAME = "Windows Registry";

    /** the file name of the unnamed value */
    public static final String DEFAULT_VALUE_NAME = "(Default)";

    private static final String FS = File.separator;

    private final RegistryHive hive;

    private final long size;

    private final Node root;

    /**
     * @param stream The stream containing the registry hive.
     * @param ownership Whether the new object assumes ownership of the stream.
     */
    public RegistryFileSystem(Stream stream, Ownership ownership) {
        super(new DiscFileSystemOptions());
        hive = RegistryHive.open(stream, ownership);
        size = stream.getLength();
        root = new Node("", hive.getRoot(), null);
    }

    /** A directory (key) or a file (value of the key). */
    private static final class Node {

        final String name;
        final RegistryKey key;
        /** {@code null} if this is a directory */
        final String valueName;
        /** lazily loaded, the hive is never modified through this class */
        private Map<String, Node> children;

        Node(String name, RegistryKey key, String valueName) {
            this.name = name;
            this.key = key;
            this.valueName = valueName;
        }

        boolean isDirectory() {
            return valueName == null;
        }

        byte[] data() {
            return key.getValueData(valueName);
        }

        synchronized Map<String, Node> children() {
            if (children == null) {
                Map<String, Node> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                List<String> names = key.getSubKeyNames();
                List<RegistryKey> keys = key.getSubKeys();
                for (int i = 0; i < keys.size(); i++) {
                    add(map, names.get(i), keys.get(i), null);
                }
                for (String value : key.getValueNames()) {
                    add(map, value.isEmpty() ? DEFAULT_VALUE_NAME : value, key, value);
                }
                children = map;
            }
            return children;
        }

        private static void add(Map<String, Node> map, String rawName, RegistryKey key, String valueName) {
            String base = encode(rawName);
            String name = base;
            for (int i = 1; map.containsKey(name); i++) {
                name = base + "~" + i;
            }
            map.put(name, new Node(name, key, valueName));
        }

        private static String encode(String name) {
            if (name.equals(".") || name.equals("..")) {
                return name.replace(".", "%2E");
            }
            StringBuilder sb = new StringBuilder();
            for (char c : name.toCharArray()) {
                if (c == '/' || c == '\\' || Character.isISOControl(c)) {
                    sb.append("%%%02X".formatted((int) c));
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
    }

    /** @return {@code null} if not found */
    private Node find(String path) {
        Node node = root;
        for (String element : (path == null ? "" : path).split(Pattern.quote(FS))) {
            if (element.isEmpty()) {
                continue;
            }
            if (!node.isDirectory()) {
                return null;
            }
            node = node.children().get(element);
            if (node == null) {
                return null;
            }
        }
        return node;
    }

    private Node get(String path) {
        Node node = find(path);
        if (node == null) {
            throw new FileNotFoundException("No such file or directory: " + path);
        }
        return node;
    }

    private Collection<Node> list(String path) {
        Node node = get(path);
        if (!node.isDirectory()) {
            throw new dotnet4j.io.IOException("Not a directory: " + path);
        }
        return node.children().values();
    }

    private void search(List<String> results, String path, Pattern pattern, boolean recursive, boolean dirs, boolean files) {
        for (Node node : list(path)) {
            String childPath = Utilities.combinePaths(path, node.name);
            // the pattern always contains a dot, see Utilities#convertWildcardsToRegEx()
            String searchName = node.name.contains(".") ? node.name : node.name + ".";
            if ((node.isDirectory() ? dirs : files) && pattern.matcher(searchName).find()) {
                results.add(childPath);
            }
            if (recursive && node.isDirectory()) {
                search(results, childPath, pattern, true, dirs, files);
            }
        }
    }

    private List<String> search(String path, String searchPattern, String searchOption, boolean dirs, boolean files) {
        List<String> results = new ArrayList<>();
        search(results, path, Utilities.convertWildcardsToRegEx(searchPattern), ALL_DIRECTORIES.equalsIgnoreCase(searchOption), dirs, files);
        return results;
    }

    @Override
    public String getFriendlyName() {
        return FRIENDLY_NAME;
    }

    @Override
    public boolean directoryExists(String path) throws IOException {
        Node node = find(path);
        return node != null && node.isDirectory();
    }

    @Override
    public boolean fileExists(String path) throws IOException {
        Node node = find(path);
        return node != null && !node.isDirectory();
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
        return getFileSystemEntries(path, "*.*");
    }

    @Override
    public List<String> getFileSystemEntries(String path, String searchPattern) throws IOException {
        return search(path, searchPattern, TOP_DIRECTORY_ONLY, true, true);
    }

    @Override
    public SparseStream openFile(String path, FileMode mode, FileAccess access) throws IOException {
        if (mode != FileMode.Open && mode != FileMode.OpenOrCreate || access != FileAccess.Read) {
            throw new UnsupportedOperationException("Registry file system is read only");
        }
        Node node = get(path);
        if (node.isDirectory()) {
            throw new dotnet4j.io.IOException("Not a file: " + path);
        }
        return SparseStream.fromStream(new MemoryStream(node.data(), false), Ownership.Dispose);
    }

    @Override
    public Map<String, Object> getAttributes(String path) throws IOException {
        return FileAttributes.toMap(get(path).isDirectory() ?
                EnumSet.of(FileAttributes.ReadOnly, FileAttributes.Directory) :
                EnumSet.of(FileAttributes.ReadOnly));
    }

    /** Values have no time stamp, so the one of the key is used. */
    @Override
    public long getLastWriteTimeUtc(String path) throws IOException {
        return get(path).key.getTimestamp();
    }

    @Override
    public long getCreationTimeUtc(String path) throws IOException {
        return getLastWriteTimeUtc(path);
    }

    @Override
    public long getLastAccessTimeUtc(String path) throws IOException {
        return getLastWriteTimeUtc(path);
    }

    @Override
    public long getFileLength(String path) throws IOException {
        Node node = get(path);
        return node.isDirectory() ? 0 : node.data().length;
    }

    @Override
    public long getSize() throws IOException {
        return size;
    }

    @Override
    public long getUsedSpace() throws IOException {
        return size;
    }

    @Override
    public long getAvailableSpace() throws IOException {
        return 0;
    }

    @Override
    public void close() throws IOException {
        hive.close();
        super.close();
    }
}
