// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.util.ULocale;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** Needs a data file that no class names: keyTypeData.res refers to timezoneTypes.res. */
public class LocaleTypesSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println(ULocale.toUnicodeLocaleType("timezone", "America/New_York"));
        out.println(ULocale.toUnicodeLocaleType("timezone", "US/Eastern"));
        out.println(ULocale.toLegacyType("timezone", "deber"));
        out.println(ULocale.toUnicodeLocaleType("collation", "phonebook"));
    }
}
