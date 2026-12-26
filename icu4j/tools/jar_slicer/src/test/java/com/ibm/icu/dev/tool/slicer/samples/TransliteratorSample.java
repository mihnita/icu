// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.text.Transliterator;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** Needs the translit folder. */
public class TransliteratorSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println(Transliterator.getInstance("Any-Latin; Upper").transliterate("αβ東д"));
        out.println(Transliterator.createFromRules("x", "a>b;", 0).transliterate("aa"));
        out.println(Transliterator.getInstance("Any-Name").transliterate("a"));
        out.println(Collections.list(Transliterator.getAvailableIDs()).size());
    }
}
