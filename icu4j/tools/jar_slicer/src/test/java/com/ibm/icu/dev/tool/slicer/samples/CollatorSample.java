// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.text.AlphabeticIndex;
import com.ibm.icu.text.Collator;
import com.ibm.icu.text.RuleBasedCollator;
import com.ibm.icu.text.StringSearch;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Needs the coll folder, and the rule builder that is loaded by reflection. */
public class CollatorSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.println(Collator.getInstance(Locale.forLanguageTag("sv")).compare("ä", "z"));
        out.println(Collator.getInstance(Locale.GERMAN).compare("ä", "z"));
        out.println(new RuleBasedCollator("&a<z").compare("z", "b"));
        out.println(Collator.getAvailableLocales().length);
        out.println(new StringSearch("nt", "content").first());
        out.println(new AlphabeticIndex<String>(Locale.JAPANESE).getBucketLabels());
    }
}
