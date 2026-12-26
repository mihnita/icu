// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** What the slicer has to know about how ICU4J works inside. See slicer-rules.txt. */
final class SlicerRules {
    /** A ProGuard rule that is needed if a class is still there after shrinking. */
    static final class When {
        final String className;
        final String rule;

        When(String className, String rule) {
            this.className = className;
            this.rule = rule;
        }
    }

    final List<String> always = new ArrayList<>();
    final List<When> when = new ArrayList<>();
    final Set<String> reviewed = new TreeSet<>();
    final Set<String> noLocaleData = new TreeSet<>();
    final Map<String, String> dataNeeds = new HashMap<>();

    private SlicerRules() {}

    static SlicerRules load() throws IOException {
        try (InputStream in = SlicerRules.class.getResourceAsStream("slicer-rules.txt")) {
            return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    static SlicerRules parse(Reader reader) throws IOException {
        SlicerRules rules = new SlicerRules();
        BufferedReader lines = new BufferedReader(reader);
        for (String line = lines.readLine(); line != null; line = lines.readLine()) {
            line = line.trim();
            if (!line.isEmpty() && !line.startsWith("#")) {
                rules.add(line);
            }
        }
        return rules;
    }

    private void add(String line) {
        String[] typeAndValue = line.split("\\s+", 2);
        String value = typeAndValue.length == 2 ? typeAndValue[1] : "";
        String[] words = value.split("\\s+");
        switch (typeAndValue[0]) {
            case "always":
                always.add(value);
                return;
            case "when":
                String[] parts = value.split("\\s*=>\\s*", 2);
                if (parts.length == 2) {
                    when.add(new When(parts[0], parts[1]));
                    return;
                }
                break;
            case "reviewed":
                Collections.addAll(reviewed, words);
                return;
            case "no-locale-data":
                Collections.addAll(noLocaleData, words);
                return;
            case "data-needs":
                if (words.length == 2) {
                    dataNeeds.put(words[0], words[1]);
                    return;
                }
                break;
            default:
                break;
        }
        throw new SlicerException("bad line in slicer-rules.txt: " + line);
    }
}
