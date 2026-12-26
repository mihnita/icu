// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Executable;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class EntryPointsTest {
    /** Only for its signatures. */
    public static class Fixture {
        public Fixture(String s) {}

        public void method(int i, String[] s, Map.Entry<String, String> e) {}

        public void noParameters() {}
    }

    @Test
    public void methodNames() throws ReflectiveOperationException {
        Executable m =
                Fixture.class.getMethod("method", int.class, String[].class, Map.Entry.class);
        assertTrue(EntryPoints.matches("method", m));
        assertTrue(EntryPoints.matches("method(int, String[], Entry)", m));
        assertTrue(EntryPoints.matches("method(int,String...,Map.Entry)", m));
        assertTrue(EntryPoints.matches("method(int, java.lang.String[], java.util.Map$Entry)", m));
        assertFalse(EntryPoints.matches("metho", m));
        assertFalse(EntryPoints.matches("method()", m));
        assertFalse(EntryPoints.matches("method(int, String, Entry)", m));
        assertFalse(EntryPoints.matches("method(int, String[])", m));
        assertFalse(EntryPoints.matches("method(int, String[], ntry)", m));
        assertFalse(EntryPoints.matches("method(int, String[], Entry", m));

        Executable none = Fixture.class.getMethod("noParameters");
        assertTrue(EntryPoints.matches("noParameters()", none));
        assertFalse(EntryPoints.matches("noParameters(int)", none));
    }

    @Test
    public void constructors() throws ReflectiveOperationException {
        Executable c = Fixture.class.getConstructor(String.class);
        assertTrue(EntryPoints.matches("new", c));
        assertTrue(EntryPoints.matches("new(String)", c));
        assertFalse(EntryPoints.matches("new()", c));
        assertFalse(EntryPoints.matches("Fixture", c));
    }
}
