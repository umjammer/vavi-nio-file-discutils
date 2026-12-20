/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package discUtils.registry;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import discUtils.core.internal.Utilities;
import dotnet4j.security.accessControl.RegistrySecurity;
import dotnet4j.util.compat.StringUtilities;
import dotnet4j.win32.RegistryValueOptions;
import vavi.util.ByteUtil;
import vavi.util.win32.registry.Registry;
import vavi.util.win32.registry.Registry.TreeRecord;


/**
 * A key within a Windows 9x registry hive, read only.
 * <p>
 * The format has neither class names, time stamps nor security descriptors.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026-12-21 nsano initial version <br>
 * @see RegistryHiveCreg
 */
public final class RegistryKeyCreg implements RegistryKey {

    private static final String FS = File.separator;

    private final RegistryHiveCreg hive;

    /** {@code null} if this is the root key */
    private final RegistryKeyCreg parent;

    private final TreeRecord record;

    RegistryKeyCreg(RegistryHiveCreg hive, RegistryKeyCreg parent, TreeRecord record) {
        this.hive = hive;
        this.parent = parent;
        this.record = record;
    }

    /** @return always {@code null}, not supported by the format */
    @Override
    public String getClassName() {
        return null;
    }

    @Override
    public EnumSet<RegistryKeyFlags> getFlags() {
        return parent == null ? EnumSet.of(RegistryKeyFlags.Root, RegistryKeyFlags.Normal) : EnumSet.of(RegistryKeyFlags.Normal);
    }

    @Override
    public String getName() {
        if (parent != null && parent.parent != null) {
            return parent.getName() + FS + record;
        }
        return record.toString();
    }

    @Override
    public RegistryKey getParent() {
        return parent;
    }

    @Override
    public int getSubKeyCount() {
        return getSubKeys().size();
    }

    @Override
    public List<RegistryKey> getSubKeys() {
        return new ArrayList<>(children());
    }

    private List<RegistryKeyCreg> children() {
        List<RegistryKeyCreg> result = new ArrayList<>();
        if (record.hasChildTreeRecords()) {
            Registry registry = hive.getRegistry();
            TreeRecord child = registry.get1stChildTreeRecord(record);
            result.add(new RegistryKeyCreg(hive, this, child));
            while (child.hasNextTreeRecord()) {
                child = registry.getNextTreeRecord(child);
                result.add(new RegistryKeyCreg(hive, this, child));
            }
        }
        return result;
    }

    /** @return always 0, not supported by the format */
    @Override
    public long getTimestamp() {
        return 0;
    }

    @Override
    public int getValueCount() {
        return record.getKeySize();
    }

    /** @return always {@code null}, not supported by the format */
    @Override
    public RegistrySecurity getAccessControl() {
        return null;
    }

    @Override
    public List<String> getSubKeyNames() {
        return new ArrayList<>(children().stream().map(k -> k.record.toString()).toList());
    }

    /** @return -1 if not found */
    private int indexOf(String name) {
        String key = name == null ? "" : name;
        for (int i = 0; i < record.getKeySize(); i++) {
            if (key.equalsIgnoreCase(record.getValueName(i))) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public Object getValue(String name, Object defaultValue, RegistryValueOptions options) {
        int index = indexOf(name);
        if (index < 0) {
            return defaultValue;
        }

        byte[] data = record.getValueData(index);
        return switch (typeOf(index)) {
            case String, Link -> trim(record.getValueDataAsString(index));
            case ExpandString -> {
                String string = trim(record.getValueDataAsString(index));
                yield options == RegistryValueOptions.DoNotExpandEnvironmentNames ? string : Utilities.expandEnvironmentVariables(string);
            }
            case MultiString -> trim(record.getValueDataAsString(index)).split("\0");
            // the format doesn't guarantee the data length
            case Dword -> data.length >= 4 ? ByteUtil.readLeInt(data, 0) : data;
            case DwordBigEndian -> data.length >= 4 ? ByteUtil.readBeInt(data, 0) : data;
            default -> data;
        };
    }

    /** strings are terminated by nul or not */
    private static String trim(String string) {
        return string.replaceAll("\0+$", "");
    }

    /** {@link RegistryValueType} is defined in order of the windows constants. */
    private RegistryValueType typeOf(int index) {
        int type = record.getValueType(index);
        RegistryValueType[] types = RegistryValueType.values();
        return type >= 0 && type < types.length ? types[type] : RegistryValueType.None;
    }

    @Override
    public byte[] getValueData(String name) {
        int index = indexOf(name);
        return index < 0 ? null : record.getValueData(index).clone();
    }

    @Override
    public RegistryValueType getValueType(String name) {
        int index = indexOf(name);
        return index < 0 ? RegistryValueType.None : typeOf(index);
    }

    @Override
    public List<String> getValueNames() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < record.getKeySize(); i++) {
            names.add(record.getValueName(i));
        }
        return names;
    }

    @Override
    public RegistryKey openSubKey(String path) {
        if (path == null || path.isEmpty()) {
            return this;
        }

        String[] split = path.split(StringUtilities.escapeForRegex(FS), 2);
        for (RegistryKeyCreg child : children()) {
            if (split[0].equalsIgnoreCase(child.record.toString())) {
                return split.length == 1 ? child : child.openSubKey(split[1]);
            }
        }
        return null;
    }

    @Override
    public void setValue(String name, Object value, RegistryValueType valueType) {
        throw readOnly();
    }

    @Override
    public void deleteValue(String name, boolean throwOnMissingValue) {
        throw readOnly();
    }

    @Override
    public RegistryKey createSubKey(String subkey) {
        throw readOnly();
    }

    @Override
    public void deleteSubKeyTree(String subkey) {
        throw readOnly();
    }

    @Override
    public void deleteSubKey(String subkey, boolean throwOnMissingSubKey) {
        throw readOnly();
    }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Windows 9x registry hive is read only");
    }

    @Override
    public String toString() {
        return "Key: " + record + " " + getFlags();
    }
}
