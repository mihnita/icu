// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class DataFilterTest {
    private static final String DATA = DataFilter.DATA;

    /** The constants take the place of those in ICU classes. */
    static class UsesFiles {
        // The long and double check that the parser skips two constant pool entries for them.
        static final Object[] VALUES = {123456789012L, 1.23456789, "nfc", "confusables.cfu", "aé日"};
    }

    static class UsesFolder {
        static final String NAME = String.valueOf("com/ibm/icu/impl/data/icudata/brkitr");
    }

    static class UsesLocales {
        static final String NAME = String.valueOf("com/ibm/icu/impl/data/icudata");
    }

    private static byte[] bytes(Class<?> c) throws IOException {
        try (InputStream in =
                c.getResourceAsStream(c.getName().replaceFirst(".*\\.", "") + ".class")) {
            return in.readAllBytes();
        }
    }

    private static DataFilter filter(Class<?> c, String rules, Pattern... dropData)
            throws IOException {
        return new DataFilter(
                Map.of(c.getName(), bytes(c)),
                SlicerRules.parse(new StringReader(rules)),
                List.of(dropData));
    }

    @Test
    public void stringConstants() throws IOException {
        assertTrue(
                DataFilter.stringConstants(bytes(UsesFiles.class))
                        .containsAll(List.of("nfc", "confusables.cfu", "aé日")));
        assertFalse(DataFilter.stringConstants(bytes(UsesFiles.class)).contains("VALUES"));
    }

    @Test
    public void singleFiles() throws IOException {
        DataFilter filter = filter(UsesFiles.class, "data-needs nfc other");
        assertTrue(filter.keep(DATA + "nfc.nrm"));
        assertTrue(filter.keep(DATA + "confusables.cfu"));
        assertTrue("data-needs", filter.keep(DATA + "other.res"));
        assertTrue("always needed", filter.keep(DATA + "root.res"));
        assertFalse(filter.keep(DATA + "nfkc.nrm"));
        assertFalse(filter.keep(DATA + "de.res"));
        assertFalse(filter.keep(DATA + "brkitr/root.res"));
        assertFalse(filter.keep(DATA + "ibm-1390_P110-2003.cnv"));
        assertFalse(filter.keep("META-INF/services/java.nio.charset.spi.CharsetProvider"));
    }

    @Test
    public void folders() throws IOException {
        DataFilter filter = filter(UsesFolder.class, "", SliceConfig.glob("brkitr/*.dict", ".*"));
        assertTrue(filter.keep(DATA + "brkitr/word.brk"));
        assertTrue(filter.keep(DATA + "brkitr/root.res"));
        assertFalse("dropData", filter.keep(DATA + "brkitr/cjdict.dict"));
        assertFalse(filter.keep(DATA + "coll/de.res"));
        assertFalse(filter.keep(DATA + "de.res"));
    }

    @Test
    public void localeBundles() throws IOException {
        DataFilter filter = filter(UsesLocales.class, "");
        assertTrue(filter.keep(DATA + "de.res"));
        assertTrue(filter.keep(DATA + "sr_Latn_RS.res"));
        assertFalse(filter.keep(DATA + "coll/de.res"));
        assertEquals(1, filter.localeDataUsers.size());

        filter = filter(UsesLocales.class, "no-locale-data " + UsesLocales.class.getName());
        assertFalse(filter.keep(DATA + "de.res"));
    }
}
