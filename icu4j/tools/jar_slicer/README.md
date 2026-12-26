# ICU4J jar slicer

Creates a smaller `icu4j.jar` that contains only the public classes and methods you list in a JSON file,
and the code **and data** that they need.

## Use

You need JDK 11 or later. Build the tool once, from the root of the ICU repository:

```
mvn package -f icu4j -pl tools/jar_slicer -am -DskipTests -DskipITs
```

Then run it:

```
java -jar icu4j/tools/jar_slicer/target/tools_jar_slicer-<version>.jar \
     --config icu4j/tools/jar_slicer/example.json --icu icu4j.jar --out icu4j-small.jar
```

The jar needs the `lib` folder next to it. `--help` shows all the options.

To use ICU charsets, add a second `--icu icu4j-charset.jar`, and list `com.ibm.icu.charset.CharsetProviderICU`.
Both jars are merged into the output.

## Config file

```json
{
  "keep": [
    "com.ibm.icu.text.Normalizer2",
    {
      "class": "com.ibm.icu.text.ListFormatter",
      "methods": ["getInstance(java.util.Locale)", "format"]
    }
  ],
  "dropData": ["brkitr/cjdict.dict"]
}
```

**`keep`** (required). Each element is one of:

- **A class name**: keeps its whole public and protected API, including inherited methods and nested classes.
- **A class with `methods`**: keeps only those methods, and the public fields. Nested classes are not included; list them separately.

| To name | Write |
|---|---|
| All overloads of a method | `"format"` |
| One overload | `"format(double)"`. Types can omit the package: `"getInstance(Locale)"`. |
| A constructor | `"new"` or `"new(String)"` |
| A nested class | `com.ibm.icu.text.SpoofChecker.Builder`, or with `$` |
| Several classes in one package | `com.ibm.icu.text.Normalizer*` |

**`dropData`** (optional). Data files to remove even if they seem to be needed, relative to `com/ibm/icu/impl/data/icudata`.
**This is not checked**: missing data can fail, or silently give different results.

## What you get

- **List every ICU class that you call.** For example, `SpoofChecker` has methods that take a `UnicodeSet`. If you create one
  yourself, list `UnicodeSet` too. The tool prints the types in the signatures of what you keep that you did not list.
- **Compile your code against the small jar.** If something you call is missing, the compiler tells you.
- **Unknown classes and methods in the config file are errors.**
- **Locales are never removed.** ICU would silently fall back to another language and still list the missing locales as available.

Listing methods instead of whole classes can save a lot. For example, all of `ULocale` includes `getDisplayName`,
which needs several MB of data.

| `keep` | Size | Full jar |
|---|---|---|
| `Normalizer2` | 230 KB | 14.9 MB |
| `SpoofChecker` | 886 KB | 14.9 MB |
| `example.json` | 4.2 MB | 14.9 MB |
| `Transliterator` | 5.2 MB | 14.9 MB |
| `Collator`, `RuleBasedCollator`, `CollationKey`, `StringSearch`, `AlphabeticIndex` | 9.7 MB | 14.9 MB |

## How it works

1. **Code.** ProGuard removes unreachable code, without renaming or optimizing. ProGuard cannot see classes that ICU loads by name,
   so `slicer-rules.txt` lists them as "when X is still there, keep Y". The tool repeats the run until nothing changes.
2. **Data.** The names of data files and folders are string constants in the classes that use them. Data is kept only if a remaining
   class contains its name. When it is unclear whether locale bundles are needed, all are kept.

[ProGuard](https://github.com/Guardsquare/proguard) has the GPL 2 license. It is a Maven dependency that the tool starts as a
separate program. Do not call its classes from our code, and do not bundle it with the tool.

## Tests

`mvn verify` runs the tests. The unit tests also run with `mvn test`, but `JarSlicerIT` needs the packaged `icu4j` jars.
It slices them, runs the programs in `src/test/java/.../samples` with the full jars and with the slice, and compares the output.

To cover another feature, add a check to `ManyFeaturesSample`, and the classes that it uses to `ManyFeaturesSample.json`.

## Maintaining `slicer-rules.txt`

This file, in `src/main/resources`, is about how ICU4J works inside. Users of the tool do not need to change it. Update it when ICU4J code:

- loads a class by name or uses other reflection: add a `when` line. For reflection that ProGuard can detect but that is not
  listed, the tool prints a `WARNING`, and `JarSlicerIT` fails.
- builds the name of a data file from pieces, or adds aliases from one `.res` file to another: add a `data-needs` line.

`no-locale-data` is only an optimization, but a wrong entry removes data that is needed. Add a class only after checking that it
never opens a locale bundle in the main data folder.
