// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The JSON file that lists what to keep. See README.md for the format. */
final class SliceConfig {
    /** One element of "keep". */
    static final class Entry {
        final String className;

        /** null for the whole public API. */
        final List<String> methods;

        Entry(String className, List<String> methods) {
            this.className = className;
            this.methods = methods;
        }
    }

    final List<Entry> keep = new ArrayList<>();
    final List<Pattern> dropData = new ArrayList<>();

    private SliceConfig() {}

    static SliceConfig read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(reader);
        } catch (SlicerException e) {
            throw new SlicerException(file + ": " + e.getMessage());
        }
    }

    static SliceConfig parse(Reader reader) throws IOException {
        JsonElement json;
        try {
            JsonReader jsonReader = new JsonReader(reader);
            jsonReader.setStrictness(Strictness.STRICT);
            json = JsonParser.parseReader(jsonReader);
            if (jsonReader.peek() != JsonToken.END_DOCUMENT) {
                throw new SlicerException("unexpected text after the end");
            }
        } catch (JsonParseException | IOException e) {
            throw new SlicerException("bad JSON: " + e.getMessage());
        }

        SliceConfig config = new SliceConfig();
        JsonObject top = object(json, "the file", Set.of("keep", "dropData"));
        for (JsonElement e : array(top.get("keep"), "\"keep\"")) {
            config.keep.add(entry(e));
        }
        if (config.keep.isEmpty()) {
            throw new SlicerException("\"keep\" is empty");
        }
        if (top.has("dropData")) {
            for (JsonElement e : array(top.get("dropData"), "\"dropData\"")) {
                config.dropData.add(glob(string(e, "an element of \"dropData\""), ".*"));
            }
        }
        return config;
    }

    private static Entry entry(JsonElement json) {
        if (!json.isJsonObject()) {
            return new Entry(string(json, "an element of \"keep\" that is not an object"), null);
        }
        JsonObject entry = object(json, "an element of \"keep\"", Set.of("class", "methods"));
        String name = string(entry.get("class"), "\"class\"");
        List<String> methods = null;
        if (entry.has("methods")) {
            methods = new ArrayList<>();
            for (JsonElement m : array(entry.get("methods"), "\"methods\" of " + name)) {
                methods.add(string(m, "a method of " + name));
            }
        }
        return new Entry(name, methods);
    }

    private static JsonObject object(JsonElement e, String what, Set<String> keys) {
        if (e == null || !e.isJsonObject()) {
            throw new SlicerException(what + " must be a JSON object");
        }
        for (String key : e.getAsJsonObject().keySet()) {
            if (!keys.contains(key)) {
                throw new SlicerException(
                        "unknown key \"" + key + "\", known: " + new TreeSet<>(keys));
            }
        }
        return e.getAsJsonObject();
    }

    private static JsonArray array(JsonElement e, String what) {
        if (e == null || !e.isJsonArray()) {
            throw new SlicerException(what + " must be a JSON array");
        }
        return e.getAsJsonArray();
    }

    private static String string(JsonElement e, String what) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new SlicerException(what + " must be a string");
        }
        return e.getAsString();
    }

    /**
     * Converts a pattern where only "*" is special. The regular expression for it is a parameter.
     */
    static Pattern glob(String glob, String star) {
        return Pattern.compile(
                Arrays.stream(glob.split("\\*", -1))
                        .map(Pattern::quote)
                        .collect(Collectors.joining(star)));
    }
}
