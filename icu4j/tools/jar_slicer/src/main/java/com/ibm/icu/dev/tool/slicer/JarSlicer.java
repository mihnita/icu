// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Creates a jar with only the code and data that a config file needs. */
final class JarSlicer {
    private final List<Path> icuJars;
    private final SliceConfig config;
    private final SlicerRules rules;
    private final PrintStream log;

    JarSlicer(List<Path> icuJars, SliceConfig config, SlicerRules rules, PrintStream log) {
        this.icuJars = icuJars;
        this.config = config;
        this.rules = rules;
        this.log = log;
    }

    /**
     * Creates the jar.
     *
     * @param out the jar to create
     * @param work an existing folder for temporary files
     */
    void slice(Path out, Path work)
            throws IOException, InterruptedException, ClassNotFoundException {
        EntryPoints entryPoints = new EntryPoints(icuJars, config);
        List<String> entryRules = entryPoints.rules();
        if (!entryPoints.unlistedTypes.isEmpty()) {
            log.println(
                    "These types are used in the signatures of what you keep, but are not listed.\n"
                            + "They have only the methods that ICU itself needs."
                            + " If you call others, list them too:");
            entryPoints.unlistedTypes.forEach(t -> log.println("  " + t));
        }

        ProGuardRunner proguard = new ProGuardRunner(icuJars, work);
        Map<String, byte[]> classes = shrink(proguard, entryRules, work.resolve("shrunk.jar"));
        proguard.reflectionNotes()
                .forEach(
                        (name, note) -> {
                            if (!rules.reviewed.contains(name)) {
                                log.println(
                                        "WARNING: reflection not covered by slicer-rules.txt: "
                                                + note);
                            }
                        });
        for (Path jar : icuJars) {
            if (Jars.classNames(jar).contains(DataFilter.CHARSET_PROVIDER)
                    && !classes.containsKey(DataFilter.CHARSET_PROVIDER)) {
                log.println(
                        "WARNING: Charset.forName() will not find the ICU charsets."
                                + " If you need that, list "
                                + DataFilter.CHARSET_PROVIDER);
            }
        }
        writeJar(classes, out);
    }

    /** Adds the reflection rules of the classes that survive, until nothing changes. */
    private Map<String, byte[]> shrink(
            ProGuardRunner proguard, List<String> entryRules, Path shrunk)
            throws IOException, InterruptedException {
        Set<String> active = new LinkedHashSet<>();
        while (true) {
            List<String> all = new ArrayList<>(rules.always);
            all.addAll(entryRules);
            all.addAll(active);
            proguard.run(all, shrunk);
            Map<String, byte[]> classes = readIcuClasses(shrunk);
            boolean changed = false;
            for (SlicerRules.When w : rules.when) {
                if (classes.containsKey(w.className)) {
                    changed |= active.add(w.rule);
                }
            }
            if (!changed) {
                return classes;
            }
        }
    }

    private Map<String, byte[]> readIcuClasses(Path shrunk) throws IOException {
        Set<String> icu = new TreeSet<>();
        for (Path p : icuJars) {
            icu.addAll(Jars.classNames(p));
        }
        Map<String, byte[]> result = new TreeMap<>();
        try (ZipFile zip = new ZipFile(shrunk.toFile())) {
            for (String name : Jars.classNames(shrunk)) {
                if (icu.contains(name)) {
                    ZipEntry e = zip.getEntry(name.replace('.', '/') + ".class");
                    try (InputStream in = zip.getInputStream(e)) {
                        result.put(name, in.readAllBytes());
                    }
                }
            }
        }
        return result;
    }

    private void writeJar(Map<String, byte[]> classes, Path out) throws IOException {
        DataFilter filter = new DataFilter(classes, rules, config.dropData);
        Map<String, byte[]> entries = new TreeMap<>();
        classes.forEach((n, b) -> entries.put(n.replace('.', '/') + ".class", b));
        Map<String, long[]> report = new TreeMap<>(); // folder -> kept files, kept bytes, all files
        Manifest manifest = null;
        int allClasses = 0;
        for (Path jar : icuJars) {
            allClasses += Jars.classNames(jar).size();
            try (JarFile zip = new JarFile(jar.toFile())) {
                if (manifest == null) {
                    manifest = zip.getManifest();
                }
                for (ZipEntry e : Collections.list(zip.entries())) {
                    String name = e.getName();
                    if (e.isDirectory() || name.endsWith(".class")) {
                        continue;
                    }
                    boolean keep = filter.keep(name);
                    if (name.startsWith(DataFilter.DATA)) {
                        long[] r = report.computeIfAbsent(folder(name), k -> new long[3]);
                        r[2]++;
                        if (keep) {
                            r[0]++;
                            r[1] += e.getSize();
                        }
                    }
                    if (keep) {
                        try (InputStream in = zip.getInputStream(e)) {
                            entries.put(name, in.readAllBytes());
                        }
                    }
                }
            }
        }

        Files.createDirectories(out.getParent());
        try (OutputStream os = Files.newOutputStream(out);
                ZipOutputStream zip = new ZipOutputStream(os)) {
            put(zip, "META-INF/MANIFEST.MF", null, manifest(manifest, classes.keySet()));
            Set<String> folders = new TreeSet<>();
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                // ICU lists the available locales by looking up folders in the jar.
                String name = e.getKey();
                for (int i = name.indexOf('/'); i >= 0; i = name.indexOf('/', i + 1)) {
                    if (folders.add(name.substring(0, i + 1))) {
                        put(zip, name.substring(0, i + 1), null, null);
                    }
                }
                put(zip, name, e.getValue(), null);
            }
        }

        log.printf("%nClasses: %d of %d%nData:%n", classes.size(), allClasses);
        report.forEach(
                (f, r) ->
                        log.printf(
                                "  %-10s %4d of %4d files, %,6d KB%n", f, r[0], r[2], r[1] / 1024));
        if (!filter.localeDataUsers.isEmpty()) {
            log.println("Locale bundles in main are needed by: " + filter.localeDataUsers);
        }
        long before = 0;
        for (Path p : icuJars) {
            before += Files.size(p);
        }
        log.printf(
                "%nCreated %s: %,d KB, was %,d KB%n", out, Files.size(out) / 1024, before / 1024);
    }

    private static String folder(String entry) {
        String path = entry.substring(DataFilter.DATA.length());
        int slash = path.indexOf('/');
        return slash < 0 ? "main" : path.substring(0, slash);
    }

    private static Manifest manifest(Manifest original, Set<String> classes) {
        Manifest m = original == null ? new Manifest() : new Manifest(original);
        Attributes a = m.getMainAttributes();
        a.putIfAbsent(Attributes.Name.MANIFEST_VERSION, "1.0");
        // Do not claim to export packages that are now empty.
        String exports = a.getValue("Export-Package");
        if (exports != null) {
            Set<String> packages =
                    classes.stream()
                            .map(c -> c.substring(0, c.lastIndexOf('.')))
                            .collect(Collectors.toSet());
            String left =
                    Arrays.stream(exports.split("\\s*,\\s*"))
                            .filter(packages::contains)
                            .collect(Collectors.joining(","));
            a.remove(new Attributes.Name("Export-Package"));
            if (!left.isEmpty()) {
                a.putValue("Export-Package", left);
            }
        }
        a.putValue("Icu-Slice", "true");
        return m;
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes, Manifest manifest)
            throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(315576000000L); // 1980-01-01, for reproducible output
        zip.putNextEntry(e);
        if (manifest != null) {
            manifest.write(zip);
        } else if (bytes != null) {
            zip.write(bytes);
        }
        zip.closeEntry();
    }
}
