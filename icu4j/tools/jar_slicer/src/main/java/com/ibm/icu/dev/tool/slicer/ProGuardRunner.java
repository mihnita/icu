// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Runs ProGuard, only to remove unused code.
 *
 * <p>ProGuard has the GPL 2 license. It runs as a separate program. Do not call its classes from
 * here.
 */
final class ProGuardRunner {
    /** The JDK modules that ICU4J uses. */
    private static final List<String> JDK_MODULES =
            List.of("java.base", "java.logging", "java.xml", "java.desktop");

    private static final Pattern REFLECTION_NOTE =
            Pattern.compile("Note: (com\\.ibm\\.icu\\.\\S+) (calls|accesses) .*");

    private final List<Path> icuJars;
    private final Path work;
    private final Path jdkJar;
    private final Path log;

    ProGuardRunner(List<Path> icuJars, Path work) throws IOException {
        this.icuJars = icuJars;
        this.work = work;
        this.jdkJar = work.resolve("jdk.jar");
        this.log = work.resolve("proguard.log");
        copyJdkClasses();
    }

    /**
     * ProGuard cannot read the classes of the running JDK, and most new JDKs have no jmods folder.
     */
    private void copyJdkClasses() throws IOException {
        FileSystem jrt = FileSystems.getFileSystem(URI.create("jrt:/"));
        try (OutputStream os = Files.newOutputStream(jdkJar);
                ZipOutputStream zip = new ZipOutputStream(os)) {
            zip.setLevel(Deflater.BEST_SPEED);
            for (String module : JDK_MODULES) {
                Path root = jrt.getPath("modules", module);
                List<Path> classes;
                try (Stream<Path> files = Files.walk(root)) {
                    classes =
                            files.filter(p -> p.toString().endsWith(".class"))
                                    .filter(p -> !p.endsWith("module-info.class"))
                                    .collect(Collectors.toList());
                }
                for (Path p : classes) {
                    zip.putNextEntry(new ZipEntry(root.relativize(p).toString()));
                    Files.copy(p, zip);
                    zip.closeEntry();
                }
            }
        }
    }

    /** Writes the classes that are reachable from the rules. */
    void run(List<String> rules, Path outJar) throws IOException, InterruptedException {
        List<String> lines = new ArrayList<>();
        for (Path p : icuJars) {
            lines.add("-injars '" + p + "'(com/ibm/icu/**.class)");
        }
        lines.add("-outjars '" + outJar + "'");
        lines.add("-libraryjars '" + jdkJar + "'");
        // Shrink only. Renaming breaks ICU's data loading and serialization.
        lines.add("-dontobfuscate");
        lines.add("-dontoptimize");
        lines.addAll(rules);
        Path configFile = work.resolve("proguard.pro");
        Files.write(configFile, lines, StandardCharsets.UTF_8);
        Files.deleteIfExists(outJar);

        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        // ProGuard is a dependency of this program, so it is on the same class path.
        String classPath = System.getProperty("java.class.path");
        Process process =
                new ProcessBuilder(java, "-cp", classPath, "proguard.ProGuard", "@" + configFile)
                        .redirectErrorStream(true)
                        .redirectOutput(log.toFile())
                        .start();
        if (process.waitFor() != 0 || !Files.exists(outJar)) {
            throw new SlicerException("ProGuard failed:\n" + String.join("\n", readLog()));
        }
    }

    /** The ICU classes where ProGuard found reflection that it cannot follow, with its message. */
    Map<String, String> reflectionNotes() throws IOException {
        Map<String, String> result = new TreeMap<>();
        for (String line : readLog()) {
            Matcher m = REFLECTION_NOTE.matcher(line);
            if (m.matches()) {
                result.put(m.group(1), line);
            }
        }
        return result;
    }

    private List<String> readLog() throws IOException {
        // The encoding is unknown, but only file names can be non-ASCII.
        return Files.readAllLines(log, StandardCharsets.ISO_8859_1);
    }
}
