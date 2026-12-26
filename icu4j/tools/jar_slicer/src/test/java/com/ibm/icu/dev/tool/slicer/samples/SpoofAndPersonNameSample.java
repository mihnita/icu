// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.text.PersonName;
import com.ibm.icu.text.PersonNameFormatter;
import com.ibm.icu.text.SimplePersonName;
import com.ibm.icu.text.SpoofChecker;
import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.ULocale;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** Two unrelated features, with a config file that lists only the methods used here. */
public class SpoofAndPersonNameSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        SpoofChecker checker =
                new SpoofChecker.Builder()
                        .setAllowedChars(new UnicodeSet("[[:Latin:][0-9]]"))
                        .setAllowedLocales(Set.of(ULocale.forLanguageTag("en")))
                        .build();
        out.println(checker.areConfusable("paypal", "p\u0430yp\u0430l"));
        out.println(checker.failsChecks("p\u0430ypal"));
        out.println(checker.failsChecks("paypal"));

        for (String tag : new String[] {"en", "de", "ja", "es-MX", "th", "hu"}) {
            Locale locale = Locale.forLanguageTag(tag);
            PersonName name =
                    SimplePersonName.builder()
                            .setLocale(locale)
                            .addField(PersonName.NameField.GIVEN, null, "María José")
                            .addField(PersonName.NameField.SURNAME, null, "García")
                            .build();
            PersonNameFormatter formatter =
                    PersonNameFormatter.builder()
                            .setLocale(locale)
                            .setLength(PersonNameFormatter.Length.MEDIUM)
                            .build();
            out.println(tag + ": " + formatter.formatToString(name));
        }
    }
}
