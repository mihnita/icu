// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class SliceConfigTest {
    private static SliceConfig parse(String json) throws IOException {
        return SliceConfig.parse(new StringReader(json));
    }

    private static void assertError(String expected, String json) {
        SlicerException e = assertThrows(json, SlicerException.class, () -> parse(json));
        assertTrue(e.getMessage(), e.getMessage().contains(expected));
    }

    @Test
    public void classesAndMethods() throws IOException {
        SliceConfig config =
                parse(
                        "{\"keep\": [\"a.A\", {\"class\": \"b.B\"},"
                                + " {\"class\": \"c.C\", \"methods\": [\"x\", \"y(int)\"]},"
                                + " {\"class\": \"d.D\", \"methods\": []}]}");
        assertEquals(4, config.keep.size());
        assertEquals("a.A", config.keep.get(0).className);
        assertNull(config.keep.get(0).methods);
        assertNull(config.keep.get(1).methods);
        assertEquals(List.of("x", "y(int)"), config.keep.get(2).methods);
        assertEquals(List.of(), config.keep.get(3).methods);
        assertTrue(config.dropData.isEmpty());
    }

    @Test
    public void dropData() throws IOException {
        SliceConfig config = parse("{\"keep\": [\"A\"], \"dropData\": [\"brkitr/*.dict\"]}");
        assertTrue(config.dropData.get(0).matcher("brkitr/cjdict.dict").matches());
        assertFalse(config.dropData.get(0).matcher("brkitr/word.brk").matches());
        assertFalse(config.dropData.get(0).matcher("brkitr/xdict").matches());
    }

    @Test
    public void errors() {
        assertError("the file must be a JSON object", "");
        assertError("bad JSON", "{\"keep\": [\"A\",]}");
        assertError("bad JSON", "{keep: [\"A\"]}");
        assertError("bad JSON", "{\"keep\": [\"A\"]");
        assertError("the file must be a JSON object", "[]");
        assertError("\"keep\" must be a JSON array", "{}");
        assertError("\"keep\" must be a JSON array", "{\"keep\": \"A\"}");
        assertError("\"keep\" is empty", "{\"keep\": []}");
        assertError("must be a string", "{\"keep\": [1]}");
        assertError("must be a string", "{\"keep\": [null]}");
        assertError("\"class\" must be a string", "{\"keep\": [{\"methods\": [\"x\"]}]}");
        assertError(
                "\"methods\" of A must be a JSON array",
                "{\"keep\": [{\"class\": \"A\", \"methods\": \"x\"}]}");
        assertError("unknown key \"drop\"", "{\"keep\": [\"A\"], \"drop\": []}");
        assertError("unknown key \"method\"", "{\"keep\": [{\"class\": \"A\", \"method\": []}]}");
    }

    @Test
    public void textAfterTheEnd() {
        assertThrows(SlicerException.class, () -> parse("{\"keep\": [\"A\"]} x"));
        assertThrows(SlicerException.class, () -> parse("{\"keep\": [\"A\"]} {}"));
    }
}
