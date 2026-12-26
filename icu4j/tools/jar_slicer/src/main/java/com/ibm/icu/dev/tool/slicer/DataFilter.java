// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Decides which data to keep.
 *
 * <p>ICU opens data by name, and the names are string constants in the classes that use them. So
 * data is kept if a remaining class contains its name.
 */
final class DataFilter {
    static final String DATA = "com/ibm/icu/impl/data/icudata/";

    /** Found by the JDK through META-INF/services. */
    static final String CHARSET_PROVIDER = "com.ibm.icu.charset.CharsetProviderICU";

    private static final String DATA_NAME = "com/ibm/icu/impl/data/icudata";
    private static final String DURATION_DATA = "com/ibm/icu/impl/duration/impl/data/";
    private static final Pattern LOCALE_BUNDLE = Pattern.compile("[a-z]{2,3}(_\\w+)?\\.res");

    /** Infrastructure that every resource bundle folder needs. */
    private static final Set<String> BUNDLE_BASICS =
            Set.of("root.res", "pool.res", "res_index.res");

    private final Set<String> strings = new TreeSet<>();

    /** The classes that need the locale bundles in the main data folder. */
    final Set<String> localeDataUsers = new TreeSet<>();

    private final Set<String> classes;
    private final List<Pattern> dropData;

    DataFilter(Map<String, byte[]> classes, SlicerRules rules, List<Pattern> dropData)
            throws IOException {
        this.dropData = dropData;
        this.classes = classes.keySet();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            if (e.getKey().equals("com.ibm.icu.impl.ICUData")) {
                continue; // Defines all the names. They are inlined where they are used.
            }
            Set<String> s = stringConstants(e.getValue());
            strings.addAll(s);
            if (s.contains(DATA_NAME) && !rules.noLocaleData.contains(e.getKey())) {
                localeDataUsers.add(e.getKey());
            }
        }
        for (Map.Entry<String, String> e : rules.dataNeeds.entrySet()) {
            if (strings.contains(e.getKey())) {
                strings.add(e.getValue());
            }
        }
    }

    /** Whether to keep a jar entry that is not a class. */
    boolean keep(String entry) {
        if (entry.startsWith(DATA)) {
            return keepIcuData(entry.substring(DATA.length()));
        }
        if (entry.startsWith(DURATION_DATA)) {
            return strings.contains("data/index.txt");
        }
        if (entry.startsWith("META-INF/services/")) {
            return classes.contains(CHARSET_PROVIDER);
        }
        return entry.equals("com/ibm/icu/ICUConfig.properties");
    }

    private boolean keepIcuData(String path) {
        for (Pattern p : dropData) {
            if (p.matcher(path).matches()) {
                return false;
            }
        }
        int slash = path.indexOf('/');
        if (slash >= 0) {
            String folder = path.substring(0, slash);
            return strings.stream()
                    .anyMatch(
                            s ->
                                    s.equals(DATA_NAME + '/' + folder)
                                            || s.startsWith(DATA + folder + '/')
                                            || s.startsWith(folder + '/'));
        }
        if (path.endsWith(".cnv")) { // The names come from cnvalias.icu.
            return classes.contains("com.ibm.icu.charset.CharsetMBCS");
        }
        if (LOCALE_BUNDLE.matcher(path).matches()) {
            return !localeDataUsers.isEmpty();
        }
        return BUNDLE_BASICS.contains(path)
                || strings.contains(path)
                || strings.contains(path.substring(0, path.lastIndexOf('.')));
    }

    /** Reads the string constants of a class file. */
    static Set<String> stringConstants(byte[] classFile) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(classFile));
        in.readInt(); // magic
        in.readInt(); // version
        int count = in.readUnsignedShort();
        String[] utf8 = new String[count];
        List<Integer> refs = new ArrayList<>();
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            switch (tag) {
                case 1: // Utf8
                    utf8[i] = in.readUTF();
                    break;
                case 8: // String
                    refs.add(in.readUnsignedShort());
                    break;
                case 7: // Class
                case 16: // MethodType
                case 19: // Module
                case 20: // Package
                    in.readUnsignedShort();
                    break;
                case 15: // MethodHandle
                    in.readUnsignedByte();
                    in.readUnsignedShort();
                    break;
                case 5: // Long
                case 6: // Double
                    in.readLong();
                    i++;
                    break;
                case 3: // Integer
                case 4: // Float
                case 9: // Fieldref
                case 10: // Methodref
                case 11: // InterfaceMethodref
                case 12: // NameAndType
                case 17: // Dynamic
                case 18: // InvokeDynamic
                    in.readInt();
                    break;
                default:
                    throw new IOException("unknown constant pool tag " + tag);
            }
        }
        return refs.stream().map(r -> utf8[r]).collect(Collectors.toSet());
    }
}
