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

import java.util.EnumSet;
import java.util.List;

import dotnet4j.security.accessControl.RegistrySecurity;
import dotnet4j.win32.RegistryValueOptions;


/**
 * A key within a registry hive.
 *
 * @see RegistryHive#getRoot()
 */
public interface RegistryKey {

    /**
     * Gets the class name of this registry key. Class name is rarely used.
     */
    String getClassName();

    /**
     * Gets the flags of this registry key.
     */
    EnumSet<RegistryKeyFlags> getFlags();

    /**
     * Gets the name of this key.
     */
    String getName();

    /**
     * Gets the parent key, or {@code null} if this is the root key.
     */
    RegistryKey getParent();

    /**
     * Gets the number of child keys.
     */
    int getSubKeyCount();

    /**
     * Gets an enumerator over all sub child keys.
     */
    List<RegistryKey> getSubKeys();

    /**
     * Gets the time the key was last modified.
     */
    long getTimestamp();

    /**
     * Gets the number of values in this key.
     */
    int getValueCount();

    /**
     * Gets the Security Descriptor applied to the registry key.
     *
     * @return The security descriptor as a RegistrySecurity instance.
     */
    RegistrySecurity getAccessControl();

    /**
     * Gets the names of all child sub keys.
     *
     * @return The names of the sub keys.
     */
    List<String> getSubKeyNames();

    /**
     * Gets a named value stored within this key.
     *
     * The mapping from registry type of .NET type is as follows:
     *
     * <pre>
     * Value Type:     .NET type
     *
     * String:         string
     * ExpandString:   string
     * Link:           string
     * DWord:          uint
     * DWordBigEndian: uint
     * MultiString:    string[]
     * QWord:          ulong
     * </pre>
     *
     * @param name The name of the value to retrieve.
     * @return The value as a .NET object.
     */
    default Object getValue(String name) {
        return getValue(name, null, RegistryValueOptions.None);
    }

    /**
     * Gets a named value stored within this key.
     *
     * The mapping from registry type of .NET type is as follows:
     *
     * <pre>
     * Value Type:     .NET type
     *
     * String:         string
     * ExpandString:   string
     * Link:           string
     * DWord:          uint
     * DWordBigEndian: uint
     * MultiString:    string[]
     * QWord:          ulong
     * </pre>
     *
     * @param name The name of the value to retrieve.
     * @param defaultValue The default value to return, if no existing value is
     *            stored.
     * @return The value as a .NET object.
     */
    default Object getValue(String name, Object defaultValue) {
        return getValue(name, defaultValue, RegistryValueOptions.None);
    }

    /**
     * Gets a named value stored within this key.
     *
     * The mapping from registry type of .NET type is as follows:
     *
     * <pre>
     * Value Type:     .NET type
     *
     * String:         string
     * ExpandString:   string
     * Link:           string
     * DWord:          uint
     * DWordBigEndian: uint
     * MultiString:    string[]
     * QWord:          ulong
     * </pre>
     *
     * @param name The name of the value to retrieve.
     * @param defaultValue The default value to return, if no existing value is
     *            stored.
     * @param options flags controlling how the value is processed before it's
     *            returned.
     * @return The value as a .NET object.
     */
    Object getValue(String name, Object defaultValue, RegistryValueOptions options);

    /**
     * Sets a named value stored within this key.
     *
     * @param name The name of the value to store.
     * @param value The value to store.
     */
    default void setValue(String name, Object value) {
        setValue(name, value, RegistryValueType.None);
    }

    /**
     * Sets a named value stored within this key.
     *
     * @param name The name of the value to store.
     * @param value The value to store.
     * @param valueType The registry type of the data.
     */
    void setValue(String name, Object value, RegistryValueType valueType);

    /**
     * Deletes a named value stored within this key.
     *
     * @param name The name of the value to delete.
     */
    default void deleteValue(String name) {
        deleteValue(name, true);
    }

    /**
     * Deletes a named value stored within this key.
     *
     * @param name The name of the value to delete.
     * @param throwOnMissingValue Throws ArgumentException if {@code name}
     *            doesn't exist.
     */
    void deleteValue(String name, boolean throwOnMissingValue);

    /**
     * Gets the type of a named value.
     *
     * @param name The name of the value to inspect.
     * @return The value's type.
     */
    RegistryValueType getValueType(String name);

    /**
     * Gets the names of all values in this key.
     *
     * @return An array of strings containing the value names.
     */
    List<String> getValueNames();

    /**
     * Creates or opens a subkey.
     *
     * @param subkey The relative path the the subkey.
     * @return The subkey.
     */
    RegistryKey createSubKey(String subkey);

    /**
     * Opens a sub key.
     *
     * @param path The relative path to the sub key.
     * @return The sub key, or {@code null} if not found.
     */
    RegistryKey openSubKey(String path);

    /**
     * Deletes a subkey and any child subkeys recursively. The string subkey is
     * not case-sensitive.
     *
     * @param subkey The subkey to delete.
     */
    void deleteSubKeyTree(String subkey);

    /**
     * Deletes the specified subkey. The string subkey is not case-sensitive.
     *
     * @param subkey The subkey to delete.
     */
    default void deleteSubKey(String subkey) {
        deleteSubKey(subkey, true);
    }

    /**
     * Deletes the specified subkey. The string subkey is not case-sensitive.
     *
     * @param subkey The subkey to delete.
     * @param throwOnMissingSubKey {@code true} to throw an argument exception
     *            if {@code subkey} doesn't exist.
     */
    void deleteSubKey(String subkey, boolean throwOnMissingSubKey);

    /**
     * Gets the raw data of a named value stored within this key.
     *
     * @param name The name of the value to retrieve.
     * @return The undecoded bytes, or {@code null} if not found.
     */
    byte[] getValueData(String name);
}
