// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.text.Normalizer2;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** A single class with little data. */
public class NormalizerSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println(Normalizer2.getNFKCInstance().normalize("ﬁ"));
        out.println(Normalizer2.getNFDInstance().normalize("é").length());
        out.println(Normalizer2.getNFKCCasefoldInstance().normalize("AB"));
        out.println(Normalizer2.getNFKCSimpleCasefoldInstance().normalize("AB"));
    }
}
