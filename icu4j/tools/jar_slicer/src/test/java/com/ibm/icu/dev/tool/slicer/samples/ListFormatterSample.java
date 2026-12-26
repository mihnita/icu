// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.text.ListFormatter;
import com.ibm.icu.text.Normalizer2;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Uses example.json, the example in README.md. */
public class ListFormatterSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println(ListFormatter.getInstance(Locale.FRENCH).format("a", "b", "c"));
        out.println(ListFormatter.getInstance(Locale.JAPANESE).format("a", "b", "c"));
        out.println(Normalizer2.getNFCInstance().normalize("e\u0301"));
    }
}
