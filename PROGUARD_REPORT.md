# Running ProGuard on ICU4J: traps and mitigation

Scope: `icu4j/main`, published as `icu4j` (shaded) and `icu4j-charset`.

> **Update:** the goal is to let users extract only the classes and methods they list, not to shrink the published jars.
> The tool for that is the Maven module `icu4j/tools/jar_slicer`. It replaces the mechanism in section 3 and the always-active rules in
> section 4, which keep too much for this purpose. The traps in section 2 still apply, and the tool handles them.

## 1. Summary

- **ProGuard with default rules breaks ICU4J.** ProGuard exits with 0, but many features then fail at run time.
- **Several failures are silent.** ICU catches the reflection error and falls back, so you get `fr_CH` instead of
  `Französisch (Schweiz)`, or a wrongly formatted number, with no exception.
- **It can be made reliable.** The two rule files in section 4 give the same results as the unprocessed jars on a
  69-check probe, plus 16 objects serialized by the unprocessed jars and read by the processed one.
- **Code shrinking alone saves little.** About 80% of the `icu4j` jar is data, which ProGuard never removes.
  Trimming data is a separate step (section 5) and has the larger payoff.

**Proposal:** ship the rules inside the two jars, never rename ICU classes, trim data only by explicit choice,
and add a CI check that compares behavior before and after ProGuard.

### How this was tested

ProGuard 7.10.0 on JDK 11, using the `80.0.1-SNAPSHOT` jars in the local Maven repository. Those were built on
Nov 28, so they are slightly older than the current branch. A probe program calls the features below; its output with
the original jars is compared to its output after ProGuard. Each group of rules was also removed in turn to see what breaks.
The final rules, exactly as printed in section 4, gave no differences in three modes: shrink only, shrink and optimize, and
with aggressive flags (`-repackageclasses`, `-overloadaggressively`, `-allowaccessmodification`, 3 passes).
The optimized jar also gave no differences on JDK 25.

"Tested" below means the failure was reproduced. "By reading" means it was found in the source only.
R8 (Android) was **not** tested, and neither was the full ICU4J test suite.

## 2. The traps

Paths are relative to `icu4j/main`; `impl/`, `text/`, `util/` and `number/` are under
`core/src/main/java/com/ibm/icu/` unless another module is named.

### 2.1 Enums used through `EnumSet`, `EnumMap` and `valueOf` (tested, most widespread)

The JDK calls `values()` reflectively, and ProGuard removes it. This breaks `DateFormat`, `MessageFormat`,
`MeasureFormat`, `RuleBasedNumberFormat`, MessageFormat 2 and `ULocale` keyword handling. Typical errors are
"not an enum type", `ClassCastException` and `NullPointerException`.

Some enum names come from **data files**: `impl/locale/KeyTypeData.java:447,458,473` and
`impl/ValidIdentifiers.java:130,137`.

ProGuard's commonly used enum rule with `allowoptimization` is **not enough**: it still failed with optimization on.

### 2.2 Classes loaded by name

| Where | Loads | Without a rule |
|---|---|---|
| `text/LocaleDisplayNames.java:481` | `LocaleDisplayNamesImpl` | **Silent**: `fr_CH` instead of the name (tested) |
| `impl/LocaleDisplayNamesImpl.java:761` | `ICULangDataTables`, `ICURegionDataTables` | **Silent**: `fr (CH)` (tested) |
| `text/TimeZoneNames.java:146` | `TimeZoneNamesFactoryImpl` | **Silent**: `GMT-05:00` (tested) |
| `util/Holiday.java:50,165` | `HolidayBundle*`, via `ResourceBundleWrapper.java:216` | **Silent**: 0 holidays (tested) |
| `text/RuleBasedNumberFormat.java:2040` | Class named in the **rule text** | **Silent**: no post-processing (tested) |
| `collate/.../RuleBasedCollator.java:237-242` | `CollationBuilder`, constructor and method | `ClassNotFoundException` for custom rules (tested) |
| `charset/.../CharsetICU.java:214` | About 20 `Charset*` classes, from a string map | `UnsupportedCharsetException` (by reading) |
| `NumberFormat:1048`, `BreakIterator:959`, `Currency:165`, `Collator:602` | Service shims | Works today, see below |
| `CurrencyData:127`, `CurrencyMetaInfo:607`, `RuleBasedNumberFormat:1419` | Currency and lenient-parse classes | Works today, see below |

The last two rows work because ProGuard recognizes `Class.forName("literal")` followed by `newInstance()`.
That is pattern matching on the bytecode, so a small refactoring can break it. I keep explicit rules for them.
Losing the currency classes would be silent, because the code catches `Throwable` and uses a fallback.

### 2.3 SPI (tested)

`icu4j-charset` registers `CharsetProviderICU` in `META-INF/services`. ProGuard keeps that file but removes the class.
The result is worse than missing ICU charsets: `Charset.forName()` throws `ServiceConfigurationError`
for any name that the JDK itself does not resolve first.

### 2.4 Serialization (tested)

About 90 source files are involved, through `readObject`, `writeReplace`, `readResolve`, `Externalizable` proxies and `serialVersionUID`.

- Without rules, none of the 16 objects written by the original jar could be read back.
- Some objects cannot even be written and read by the same processed jar.
- **Worst case, silent wrong output:** `impl/number/DecimalFormatProperties.java:613,1323,1362` stores its *private field
  names* in the stream and ignores unknown ones. If those fields are renamed, a stored `-$1,234.50` format
  is read back without error and prints `-1234.5`.

### 2.5 Data files and class names (tested)

- **Relative resource paths.** `ICUData` and `ResourceBasedPeriodFormatterDataService` find data relative to their own package.
  Renaming the package breaks it: `could not locate data data/index.txt`.
- **Jar directory entries.** `ICUResourceBundle.java:832` lists locales by scanning a directory in the jar. ProGuard drops
  directory entries, so the list **silently** shrinks from 962 to 907 (collation: 176 to 147).
- **Configuration key built from a class name.** `ICUBinary.java:290` reads `ICUBinary.class.getName() + ".dataPath"`.
  After renaming, the documented `com.ibm.icu.impl.ICUBinary.dataPath` setting is silently ignored.

### 2.6 Renaming and access changes (tested)

- The shims are package-private. With `-repackageclasses`, callers move to another package and get `IllegalAccessException`.
- `number/LocalizedNumberFormatter.java:33` uses `AtomicLongFieldUpdater` with a field name. With the aggressive flags it
  failed with "Must be long type", which breaks nearly all number formatting. The likely flag is `-overloadaggressively`.
- `Calendar.getDisplayName()`, `DecimalFormat.toString()` and similar methods return class names.

### 2.7 The two jars depend on each other's internals (tested)

`icu4j-charset` uses `com.ibm.icu.impl` classes. If only `icu4j` is processed, classes that charset needs are removed
(`ClassNotFoundException: InvalidFormatException`). **Both jars must be processed in the same run.**

### 2.8 Extension points in the application (by reading)

ICU's rules cannot know about these, so the application must keep its own classes:

- Subclasses passed to `Transliterator.registerClass()`. The rules below keep their constructors.
- Classes named in `com.ibm.icu.text.TimeZoneNames.Factory.impl` or `com.ibm.icu.text.LocaleDisplayNames.impl`.
- Handlers listed in `urlhandler.props` (`impl/URLHandler.java:57`).
- The application's own `ResourceBundle` classes loaded through `UResourceBundle`.

### 2.9 Traps in ProGuard itself (tested)

- **It ignores rules embedded in a jar.** Files in `META-INF/proguard/` must be passed explicitly.
- **`-if` does not mean "if used".** `-if class X` was satisfied when `X` merely existed in the input. Conditional
  rules therefore save nothing, so the rules are unconditional and split by feature instead.
- **Its exit code proves nothing.** All broken builds above finished with exit code 0.

### 2.10 Not a problem

Reflection on JDK classes (`ULocale.java:4235`, `JavaTimeZone.java:47`) is unaffected, since the JDK is not processed.

## 3. Proposed mechanism

1. **Ship the rules in the jars**, as `META-INF/proguard/icu4j.pro` and `META-INF/proguard/icu4j-charset.pro`.
   They are then versioned with the code they describe. By convention, Android's R8 picks up this folder automatically.
   ProGuard users extract the files (for example with `maven-dependency-plugin:unpack`) and `-include` them.
2. **Never rename ICU classes.** ICU is open source, so renaming hides nothing, and it causes the traps in 2.5 and 2.6.
   The cost is small: 992 KB of classes instead of 831 KB in the minimal app of section 5.
3. **Trim data separately and explicitly** (section 5).
4. **Add a CI check**, as a new unpublished module, for example `main/proguard_test`:
   - Run the probe on the original jars and on the processed jars, and fail on any difference.
   - Compare ProGuard's `Note: ... dynamically` lines to an approved list. New reflection then fails the build
     until someone adds a rule for it.
5. **Optional small code changes** that remove traps at the source:
   - `ICUBinary.java:290`: use a string literal for the key.
   - `LocaleDisplayNamesImpl.DataTables.load` and the `TimeZoneNames` default: use `Class.forName("literal").newInstance()`
     directly, which ProGuard recognizes.
   - Log when a `catch (Throwable)` fallback is used, so that a missing class is no longer silent.

Steps 1, 2 and 4 are the core. Without step 4, the rules will drift out of date with no visible sign.

## 4. The rules

### `icu4j.pro`

```proguard
# Do not rename anything in ICU. Unused code is still removed.
-keepnames class com.ibm.icu.** { *; }
-keepattributes InnerClasses,EnclosingMethod

# Locale enumeration scans jar directories.
-keepdirectories com/ibm/icu/impl/data/**

# Enums. Do not add allowoptimization.
-keepclassmembers enum com.ibm.icu.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Classes loaded by name
-keep class com.ibm.icu.text.NumberFormatServiceShim { <init>(); }
-keep class com.ibm.icu.text.BreakIteratorFactory { <init>(); }
-keep class com.ibm.icu.text.CollatorServiceShim { <init>(); }
-keep class com.ibm.icu.util.CurrencyServiceShim { <init>(); }
-keep class com.ibm.icu.impl.ICUCurrencyDisplayInfoProvider { <init>(); }
-keep class com.ibm.icu.impl.ICUCurrencyMetaInfo { <init>(); }
-keep class com.ibm.icu.impl.ICULangDataTables { <init>(); }
-keep class com.ibm.icu.impl.ICURegionDataTables { <init>(); }
-keep class com.ibm.icu.impl.TimeZoneNamesFactoryImpl { <init>(); }
-keep class com.ibm.icu.impl.text.RbnfScannerProviderImpl { <init>(); }
-keep class com.ibm.icu.text.RBNFChinesePostProcessor { <init>(); }
-keep class com.ibm.icu.impl.LocaleDisplayNamesImpl {
    public static com.ibm.icu.text.LocaleDisplayNames getInstance(...);
}
-keep class com.ibm.icu.impl.coll.CollationBuilder {
    <init>(com.ibm.icu.impl.coll.CollationTailoring);
    com.ibm.icu.impl.coll.CollationTailoring parseAndBuild(java.lang.String);
}

# Only needed by com.ibm.icu.util.Holiday. Remove if unused.
-keep class com.ibm.icu.impl.data.HolidayBundle* { <init>(); }

# Transliterators registered by class, including the application's own
-keepclassmembers class * extends com.ibm.icu.text.Transliterator { <init>(); }

# Fields read by reflection
-keepclassmembers class com.ibm.icu.impl.number.DecimalFormatProperties { <fields>; }
-keepclassmembers class com.ibm.icu.text.CurrencyMetaInfo$* { public <fields>; }
-keepclassmembers class com.ibm.icu.number.LocalizedNumberFormatter { volatile long callCountInternal; }

# Serialization
-keepclassmembers class com.ibm.icu.** implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keepclassmembers class com.ibm.icu.** implements java.io.Externalizable { public <init>(); }
```

### `icu4j-charset.pro`

```proguard
# Entry point, loaded through META-INF/services
-keep class com.ibm.icu.charset.CharsetProviderICU { <init>(); }

# Loaded by name from the map in CharsetICU
-keep class com.ibm.icu.charset.Charset* extends com.ibm.icu.charset.CharsetICU {
    public <init>(java.lang.String, java.lang.String, java.lang.String[]);
}
```

### Example application configuration

```
-injars  app.jar
-injars  icu4j.jar(!META-INF/maven/**)
-injars  icu4j-charset.jar(!META-INF/maven/**,!META-INF/MANIFEST.MF)
-outjars app-small.jar

-libraryjars <java.home>/jmods/java.base.jmod(!**.jar;!module-info.class)
-libraryjars <java.home>/jmods/java.logging.jmod(!**.jar;!module-info.class)
-libraryjars <java.home>/jmods/java.xml.jmod(!**.jar;!module-info.class)
-libraryjars <java.home>/jmods/java.desktop.jmod(!**.jar;!module-info.class)

-include icu4j.pro
-include icu4j-charset.pro

-keep public class my.app.Main { public static void main(java.lang.String[]); }
```

Leave out the charset jar and its rules if you do not use ICU charsets.

## 5. Size, and trimming data

Minimal app that calls only `NumberFormat.getInstance(FRANCE).format(12345.5)`, without charset:

| Configuration | Jar | Classes (compressed) |
|---|---|---|
| Original `icu4j.jar` | 15.26 MB | 2,931 KB |
| Shrink only, no ICU rules (this app works, others break) | 13.18 MB | 1,158 KB |
| Shrink only, with ICU rules | 13.44 MB | 1,391 KB |
| Shrink and optimize, with ICU rules, no renaming | 13.04 MB | 992 KB |
| Shrink only, with ICU rules, 8 data folders removed | **4.77 MB** | 1,391 KB |

The holiday classes account for about 89 KB of the cost of the rules.

Data can be removed with a filter on the input jar:

```
-injars icu4j.jar(!META-INF/maven/**,!com/ibm/icu/impl/data/icudata/translit/**,!com/ibm/icu/impl/data/icudata/rbnf/**)
```

This has its own traps, all tested on jars with data removed:

- **Removing a folder** fails loudly for some features (`unit/`: `MissingResourceException` from `MeasureFormat`)
  and silently for others (`lang/`: `fr_CH` instead of the name).
- **Removing locales** is always silent. With only en, de and fr left (7.65 MB), Spanish time zone names came out in English
  and the Canadian `US$` became `$`.
- `ULocale.getAvailableLocales()` still reported all 906 locales, because the list comes from `res_index.res`.
- Never remove `root.res`, `pool.res`, `res_index.res` or the non-locale files at the top level.

For locale trimming, the ICU data build tool with a filter file is the better choice, because it should regenerate
the index files. That route was not tested here.

## 6. Remaining limits

- The probe covers the traps above, not the whole API. Before release, also run the ICU4J tests against a processed jar.
- Test R8 before claiming Android support. It may treat `-if` and `-keepdirectories` differently.
- The rules must be reviewed whenever reflection, serialized classes or data loading change. That is what the CI check is for.
