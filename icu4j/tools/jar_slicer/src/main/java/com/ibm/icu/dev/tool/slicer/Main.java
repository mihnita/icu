// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;

/**
 * Creates a smaller ICU4J jar with only the code and data needed for the public classes and methods
 * listed in a JSON file. See README.md.
 */
public class Main {
    private static final String HELP = "help";
    private static final String CONFIG = "config";
    private static final String ICU = "icu";
    private static final String OUT = "out";
    private static final String WORK = "work";

    private static final Options OPTIONS =
            new Options()
                    .addOption(Option.builder().longOpt(HELP).desc("this text").build())
                    .addOption(
                            option(CONFIG, "JSON file with the public classes and methods to keep"))
                    .addOption(option(ICU, "icu4j.jar; repeat to add icu4j-charset.jar"))
                    .addOption(option(OUT, "the jar to create"))
                    .addOption(option(WORK, "keep the intermediate files and logs here"));

    private static Option option(String name, String description) {
        return Option.builder().longOpt(name).hasArg().argName("path").desc(description).build();
    }

    /** Runs the tool. */
    public static void main(String[] args) throws Exception {
        try {
            run(args);
        } catch (SlicerException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    static void run(String[] args)
            throws IOException, InterruptedException, ClassNotFoundException {
        CommandLine cmd;
        try {
            cmd = new DefaultParser().parse(OPTIONS, args);
        } catch (ParseException e) {
            throw new SlicerException(e.getMessage() + "; use --help to see the options");
        }
        if (cmd.hasOption(HELP)) {
            new HelpFormatter().printHelp("java -jar tools_jar_slicer.jar <options>", OPTIONS);
            return;
        }
        for (String required : List.of(CONFIG, ICU, OUT)) {
            if (!cmd.hasOption(required)) {
                throw new SlicerException(
                        "--" + required + " is required; use --help to see the options");
            }
        }
        if (!cmd.getArgList().isEmpty()) {
            throw new SlicerException("unexpected " + cmd.getArgList());
        }

        List<Path> icuJars = new ArrayList<>();
        Path out = Paths.get(cmd.getOptionValue(OUT)).toAbsolutePath();
        for (String jar : cmd.getOptionValues(ICU)) {
            Path p = existing(jar);
            if (Files.exists(out) && Files.isSameFile(p, out)) {
                throw new SlicerException("--out would overwrite an input jar");
            }
            icuJars.add(p);
        }
        SliceConfig config = SliceConfig.read(existing(cmd.getOptionValue(CONFIG)));
        JarSlicer slicer = new JarSlicer(icuJars, config, SlicerRules.load(), System.out);

        if (cmd.hasOption(WORK)) {
            Path work = Paths.get(cmd.getOptionValue(WORK)).toAbsolutePath();
            Files.createDirectories(work);
            slicer.slice(out, work);
        } else {
            Path work = Files.createTempDirectory("icu-slicer");
            try {
                slicer.slice(out, work);
            } finally {
                deleteFolder(work);
            }
        }
    }

    private static Path existing(String name) {
        Path p = Paths.get(name).toAbsolutePath();
        if (!Files.isRegularFile(p)) {
            throw new SlicerException("not found: " + p);
        }
        return p;
    }

    /** Deletes a folder that has only files. */
    private static void deleteFolder(Path folder) throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = list.collect(Collectors.toList());
        }
        for (Path p : files) {
            Files.delete(p);
        }
        Files.delete(folder);
    }
}
