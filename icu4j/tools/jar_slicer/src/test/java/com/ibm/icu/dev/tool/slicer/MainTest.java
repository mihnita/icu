// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class MainTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private static void assertError(String expected, String... args) {
        SlicerException e = assertThrows(SlicerException.class, () -> Main.run(args));
        assertTrue(e.getMessage(), e.getMessage().contains(expected));
    }

    @Test
    public void badArguments() throws IOException {
        String file = folder.newFile("exists").getPath();
        String missing = new File(folder.getRoot(), "missing").getPath();
        assertError("--config is required");
        assertError("--icu is required", "--config", file);
        assertError("--out is required", "--config", file, "--icu", file);
        assertError("not found", "--config", file, "--icu", missing, "--out", "x.jar");
        assertError("not found", "--config", missing, "--icu", file, "--out", "x.jar");
        assertError("overwrite", "--config", file, "--icu", file, "--out", file);
        assertError("--help", "--unknown");
        assertError("unexpected", "--config", file, "--icu", file, "--out", "x.jar", "more");
    }
}
