// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.text.BreakIterator;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Needs dictionaries and rules in brkitr. */
public class BreakIteratorSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        String text = "สวัสดีครับ 東京都に行く. Hello Mr. Smith";
        for (String tag : new String[] {"th", "ja", "en"}) {
            BreakIterator words = BreakIterator.getWordInstance(Locale.forLanguageTag(tag));
            words.setText(text);
            StringBuilder sb = new StringBuilder(tag);
            while (words.next() != BreakIterator.DONE) {
                sb.append(' ').append(words.current());
            }
            out.println(sb);
        }
        out.println(BreakIterator.getAvailableLocales().length);
    }
}
