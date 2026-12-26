// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.ibm.icu.charset.CharsetProviderICU;
import com.ibm.icu.util.VersionInfo;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/**
 * Slices the real jars, and runs small programs with the full jars and with the slice. The output
 * must be the same.
 */
@RunWith(JUnit4.class)
public class JarSlicerIT {
    private static final String SAMPLES = "com.ibm.icu.dev.tool.slicer.samples.";
    private static final String DATA = DataFilter.DATA;

    private static Path icu4j;
    private static Path charset;
    private static Path testClasses;

    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private String log;

    @BeforeClass
    public static void findJars() throws URISyntaxException {
        icu4j = location(VersionInfo.class);
        charset = location(CharsetProviderICU.class);
        testClasses = location(JarSlicerIT.class);
        assertTrue("run with `mvn verify`: " + icu4j, icu4j.toString().endsWith(".jar"));
        assertTrue("run with `mvn verify`: " + charset, charset.toString().endsWith(".jar"));
        assertTrue(icu4j.toString(), icu4j.getFileName().toString().startsWith("icu4j-"));
    }

    private static Path location(Class<?> c) throws URISyntaxException {
        return Paths.get(c.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private Path slice(SliceConfig config, Path... jars) throws Exception {
        // The space checks that the paths are quoted for ProGuard.
        Path work = folder.newFolder().toPath().resolve("work dir");
        Files.createDirectory(work);
        Path out = work.resolve("slice.jar");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PrintStream stream = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            new JarSlicer(Arrays.asList(jars), config, SlicerRules.load(), stream).slice(out, work);
        } finally {
            log = bytes.toString(StandardCharsets.UTF_8);
        }
        return out;
    }

    private static SliceConfig config(String sample) throws Exception {
        return SliceConfig.read(
                Paths.get(JarSlicerIT.class.getResource("samples/" + sample + ".json").toURI()));
    }

    private static SliceConfig parse(String json) throws IOException {
        return SliceConfig.parse(new StringReader(json));
    }

    private static String run(String sample, List<Path> jars, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(Paths.get(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(List.of("-Duser.language=en", "-Duser.country=US", "-cp"));
        command.add(
                testClasses
                        + File.pathSeparator
                        + jars.stream()
                                .map(Path::toString)
                                .collect(Collectors.joining(File.pathSeparator)));
        command.add(SAMPLES + sample);
        command.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(output, 0, process.waitFor());
        return output;
    }

    /** Returns the names of all the entries in the slice. */
    private Set<String> check(String sample, SliceConfig config, Path... jars) throws Exception {
        Path slice = slice(config, jars);
        String expected = run(sample, Arrays.asList(jars));
        assertFalse(expected.isEmpty());
        assertEquals(expected, run(sample, List.of(slice)));
        assertFalse(log, log.contains("reflection not covered"));
        return entries(slice);
    }

    private static Set<String> entries(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.stream()
                    .map(e -> e.getName())
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    @Test
    public void normalizer() throws Exception {
        Set<String> entries = check("NormalizerSample", config("NormalizerSample"), icu4j);
        assertTrue(entries.contains(DATA + "nfkc_cf.nrm"));
        assertTrue("folder entries", entries.contains(DATA));
        assertFalse(entries.contains(DATA + "de.res"));
        assertFalse(entries.contains(DATA + "brkitr/"));
        assertFalse(entries.contains("com/ibm/icu/text/NumberFormat.class"));
    }

    @Test
    public void readmeExample() throws Exception {
        Path example = Paths.get(System.getProperty("basedir", ""), "example.json");
        Set<String> entries = check("ListFormatterSample", SliceConfig.read(example), icu4j);
        assertTrue(entries.contains(DATA + "ja.res"));
        assertFalse(entries.contains(DATA + "coll/"));
    }

    @Test
    public void spoofAndPersonNames() throws Exception {
        Set<String> entries =
                check("SpoofAndPersonNameSample", config("SpoofAndPersonNameSample"), icu4j);
        assertTrue(entries.contains(DATA + "confusables.cfu"));
        assertFalse(entries.contains(DATA + "translit/"));
    }

    @Test
    public void localeTypes() throws Exception {
        Set<String> entries = check("LocaleTypesSample", config("LocaleTypesSample"), icu4j);
        assertTrue(entries.contains(DATA + "timezoneTypes.res"));
        assertFalse(entries.contains(DATA + "de.res"));
    }

    @Test
    public void breakIterator() throws Exception {
        Set<String> entries = check("BreakIteratorSample", config("BreakIteratorSample"), icu4j);
        assertTrue(entries.contains(DATA + "brkitr/thaidict.dict"));
        assertFalse(entries.contains(DATA + "coll/"));
    }

    @Test
    public void collator() throws Exception {
        Set<String> entries = check("CollatorSample", config("CollatorSample"), icu4j);
        assertTrue(entries.contains(DATA + "coll/sv.res"));
        assertFalse(entries.contains(DATA + "translit/"));
    }

    @Test
    public void transliterator() throws Exception {
        Set<String> entries = check("TransliteratorSample", config("TransliteratorSample"), icu4j);
        assertFalse(entries.contains(DATA + "coll/"));
    }

    @Test
    public void charsets() throws Exception {
        Set<String> entries = check("CharsetSample", config("CharsetSample"), icu4j, charset);
        assertTrue(entries.contains("META-INF/services/java.nio.charset.spi.CharsetProvider"));
        assertFalse(log, log.contains("Charset.forName()"));
    }

    @Test
    public void manyFeatures() throws Exception {
        String sample = "ManyFeaturesSample";
        Path slice = slice(config(sample), icu4j, charset);
        List<Path> full = List.of(icu4j, charset);
        String serialized = folder.newFolder().getPath();
        run(sample, full, "write", serialized);
        String expected = run(sample, full, "read", serialized);
        assertFalse(expected, expected.contains("FAILED"));
        assertEquals(expected, run(sample, List.of(slice), "read", serialized));
        // The charset jar was given, but the config file does not list its provider.
        assertTrue(log, log.contains("Charset.forName()"));
    }

    @Test
    public void outputIsReproducible() throws Exception {
        SliceConfig config = config("NormalizerSample");
        assertArrayEquals(
                Files.readAllBytes(slice(config, icu4j)), Files.readAllBytes(slice(config, icu4j)));
    }

    @Test
    public void unknownNamesAreErrors() throws IOException {
        assertError("no public class matches 'com.ibm.icu.text.Nope'", "\"com.ibm.icu.text.Nope\"");
        assertError("no public class", "\"com.ibm.icu.text.NFRule\""); // package private
        assertError(
                "no public method 'fromat' in com.ibm.icu.text.ListFormatter",
                "{\"class\": \"com.ibm.icu.text.ListFormatter\", \"methods\": [\"fromat\"]}");
        assertError(
                "there is [format(java.lang.Object[]), format(java.util.Collection)]",
                "{\"class\": \"com.ibm.icu.text.ListFormatter\", \"methods\": [\"format(int)\"]}");
    }

    private static void assertError(String expected, String element) throws IOException {
        EntryPoints entryPoints =
                new EntryPoints(List.of(icu4j), parse("{\"keep\": [" + element + "]}"));
        SlicerException e = assertThrows(SlicerException.class, entryPoints::rules);
        assertTrue(e.getMessage(), e.getMessage().contains(expected));
    }

    @Test
    public void inheritedMethods() throws Exception {
        EntryPoints entryPoints =
                new EntryPoints(
                        List.of(icu4j),
                        parse(
                                "{\"keep\": [{\"class\":"
                                        + " \"com.ibm.icu.number.LocalizedNumberFormatter\","
                                        + " \"methods\": [\"unit\"]}]}"));
        String rules = String.join("\n", entryPoints.rules());
        assertTrue(
                rules,
                rules.contains("-keep class com.ibm.icu.number.NumberFormatterSettings { com"));
        assertTrue(entryPoints.unlistedTypes.contains("com.ibm.icu.util.MeasureUnit"));
    }

    /**
     * Fails if ICU has new reflection, or if slicer-rules.txt names classes that no longer exist.
     * See README.md for how to update that file.
     */
    @Test
    public void rulesAreUpToDate() throws Exception {
        SlicerRules rules = SlicerRules.load();
        Set<String> classes = new TreeSet<>(Jars.classNames(icu4j));
        classes.addAll(Jars.classNames(charset));

        Set<String> named = new TreeSet<>(rules.reviewed);
        named.addAll(rules.noLocaleData);
        List<String> proguardRules = new ArrayList<>(rules.always);
        for (SlicerRules.When w : rules.when) {
            named.add(w.className);
            proguardRules.add(w.rule);
        }
        Pattern exactName = Pattern.compile("com\\.ibm\\.icu\\.[\\w.$]+(?![\\w.$*])");
        for (String rule : proguardRules) {
            Matcher m = exactName.matcher(rule);
            while (m.find()) {
                named.add(m.group());
            }
        }
        named.removeAll(classes);
        assertEquals("not in the jars", Set.of(), named);

        // Without entry points ProGuard removes everything, so keep all of ICU.
        ProGuardRunner proguard =
                new ProGuardRunner(List.of(icu4j, charset), folder.newFolder().toPath());
        proguard.run(
                List.of("-keep class com.ibm.icu.** { *; }"),
                folder.getRoot().toPath().resolve("all.jar"));
        Set<String> found = new TreeSet<>(proguard.reflectionNotes().keySet());
        assertFalse("ProGuard no longer reports reflection?", found.isEmpty());
        found.removeAll(rules.reviewed);
        assertEquals("reflection not covered by slicer-rules.txt", Set.of(), found);
    }
}
