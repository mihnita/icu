// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class SlicerRulesTest {
    @Test
    public void allLineTypes() throws IOException {
        SlicerRules rules =
                SlicerRules.parse(
                        new StringReader(
                                "# comment\n\n"
                                        + "always -keep class A { *; }\n"
                                        + "when a.B => -keep class C\n"
                                        + "reviewed D E\n"
                                        + "reviewed F\n"
                                        + "no-locale-data G\n"
                                        + "data-needs h i\n"));
        assertEquals(List.of("-keep class A { *; }"), rules.always);
        assertEquals(1, rules.when.size());
        assertEquals("a.B", rules.when.get(0).className);
        assertEquals("-keep class C", rules.when.get(0).rule);
        assertEquals(Set.of("D", "E", "F"), rules.reviewed);
        assertEquals(Set.of("G"), rules.noLocaleData);
        assertEquals(Map.of("h", "i"), rules.dataNeeds);
    }

    @Test
    public void badLines() {
        for (String line : List.of("whenever A => B", "when A", "data-needs a", "when")) {
            assertThrows(
                    line, SlicerException.class, () -> SlicerRules.parse(new StringReader(line)));
        }
    }

    @Test
    public void realRulesCanBeParsed() throws IOException {
        SlicerRules rules = SlicerRules.load();
        assertFalse(rules.always.isEmpty());
        assertFalse(rules.when.isEmpty());
        assertTrue(rules.reviewed.contains("com.ibm.icu.text.TimeZoneNames"));
    }
}
