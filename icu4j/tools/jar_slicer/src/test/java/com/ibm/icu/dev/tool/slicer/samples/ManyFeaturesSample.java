// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import com.ibm.icu.impl.ICUResourceBundle;
import com.ibm.icu.impl.duration.BasicPeriodFormatterService;
import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.lang.UProperty;
import com.ibm.icu.math.BigDecimal;
import com.ibm.icu.message2.MessageFormatter;
import com.ibm.icu.number.NumberFormatter;
import com.ibm.icu.text.Collator;
import com.ibm.icu.text.CurrencyMetaInfo;
import com.ibm.icu.text.DateFormat;
import com.ibm.icu.text.DateIntervalFormat;
import com.ibm.icu.text.DecimalFormat;
import com.ibm.icu.text.DecimalFormatSymbols;
import com.ibm.icu.text.ListFormatter;
import com.ibm.icu.text.LocaleDisplayNames;
import com.ibm.icu.text.MeasureFormat;
import com.ibm.icu.text.MessageFormat;
import com.ibm.icu.text.NumberFormat;
import com.ibm.icu.text.PluralRules;
import com.ibm.icu.text.RelativeDateTimeFormatter;
import com.ibm.icu.text.Replaceable;
import com.ibm.icu.text.RuleBasedCollator;
import com.ibm.icu.text.RuleBasedNumberFormat;
import com.ibm.icu.text.SpoofChecker;
import com.ibm.icu.text.StringPrep;
import com.ibm.icu.text.TimeZoneNames;
import com.ibm.icu.text.Transliterator;
import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.Calendar;
import com.ibm.icu.util.Currency;
import com.ibm.icu.util.Holiday;
import com.ibm.icu.util.Measure;
import com.ibm.icu.util.MeasureUnit;
import com.ibm.icu.util.TimeZone;
import com.ibm.icu.util.ULocale;
import com.ibm.icu.util.VersionInfo;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Small checks of many features, especially those where ICU uses reflection, serialization, or data
 * that ProGuard does not know about.
 *
 * <p>With the argument "write", only writes serialized objects to the folder in the second
 * argument. With "read", also reads them. This checks that a slice can read what the full jar has
 * written.
 */
public class ManyFeaturesSample {
    private static PrintStream out;

    /**
     * Failures are part of the output, because ICU hides some errors and we want to see them all.
     */
    private static void check(String name, Callable<Object> callable) {
        String result;
        try {
            result = String.valueOf(callable.call());
        } catch (Throwable t) {
            result = "FAILED: " + t;
        }
        // Identity hash codes differ between runs.
        out.println(name + " = " + result.replaceAll("@[0-9a-f]+", "@"));
    }

    public static void main(String[] args) throws Exception {
        out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Path folder = Paths.get(args[1]);
        if (args[0].equals("write")) {
            for (int i = 0; i < SERIALIZABLE.length; i++) {
                Files.write(folder.resolve(i + ".ser"), serialize(SERIALIZABLE[i].call()));
            }
            return;
        }
        for (int i = 0; i < SERIALIZABLE.length; i++) {
            Callable<Object> object = SERIALIZABLE[i];
            Path file = folder.resolve(i + ".ser");
            check("round trip " + i, () -> describe(deserialize(serialize(object.call()))));
            check("read " + i, () -> describe(deserialize(Files.readAllBytes(file))));
        }
        check("collator", () -> Collator.getInstance(ULocale.GERMAN).compare("ä", "b"));
        check("collator available", () -> Collator.getAvailableULocales().length);
        check("collator rules", () -> new RuleBasedCollator("&a<z").compare("z", "b"));
        check("number", () -> NumberFormat.getInstance(ULocale.FRANCE).format(12345.5));
        check("number available", () -> NumberFormat.getAvailableULocales().length);
        check(
                "currency name",
                () ->
                        Currency.getInstance("EUR")
                                .getName(ULocale.GERMAN, Currency.PLURAL_LONG_NAME, "other", null));
        check("currency symbol", () -> Currency.getInstance("USD").getSymbol(ULocale.CANADA));
        check("currency digits", () -> Currency.getInstance("JPY").getDefaultFractionDigits());
        check("currency for locale", () -> Currency.getInstance(ULocale.JAPAN));
        check("currency has metadata", () -> CurrencyMetaInfo.hasData());
        check(
                "currency metadata",
                () ->
                        CurrencyMetaInfo.getInstance()
                                .currencyInfo(
                                        CurrencyMetaInfo.CurrencyFilter.onRegion("DE")
                                                .withCurrency("EUR")));
        check(
                "locale display names",
                () -> LocaleDisplayNames.getInstance(ULocale.GERMAN).localeDisplayName("fr_CH"));
        check("ULocale display name", () -> new ULocale("fr_CH").getDisplayName(ULocale.GERMAN));
        check(
                "time zone name",
                () ->
                        TimeZone.getTimeZone("America/New_York")
                                .getDisplayName(false, TimeZone.LONG, new ULocale("es")));
        check("RBNF", () -> spellout().format(1234));
        check("RBNF lenient", () -> lenientParse("TWENTY-THREE"));
        check(
                "RBNF post processor",
                () ->
                        new RuleBasedNumberFormat(
                                        "%main:\n0: zero; 1: *one*;\n%%post-process:com.ibm.icu.text.RBNFChinesePostProcessor\n",
                                        ULocale.CHINESE)
                                .format(1));
        check("holidays", () -> Holiday.getHolidays(ULocale.US).length);
        check(
                "holiday name",
                () -> Holiday.getHolidays(ULocale.GERMANY)[0].getDisplayName(ULocale.GERMAN));
        check(
                "transliterator",
                () -> Transliterator.getInstance("Greek-Latin; Upper").transliterate("αβγ"));
        check("transliterator null", () -> Transliterator.getInstance("Null").transliterate("abc"));
        check("transliterator user", () -> userTransliterator());
        check(
                "DecimalFormat.toString",
                () ->
                        new DecimalFormat("#,##0.00", new DecimalFormatSymbols(ULocale.US))
                                .toString());
        check("locales", () -> ULocale.getAvailableLocales().length);
        check(
                "locales with aliases",
                () ->
                        ULocale.getAvailableLocalesByType(ULocale.AvailableType.WITH_LEGACY_ALIASES)
                                .size());
        check("locale folders in the jar", () -> ICUResourceBundle.getFullLocaleNameSet().size());
        check("legacy type", () -> ULocale.toLegacyType("calendar", "ethioaa"));
        check("Unicode type", () -> ULocale.toUnicodeLocaleType("collation", "phonebook"));
        check("Unicode code points type", () -> ULocale.toUnicodeLocaleType("vt", "0061"));
        check(
                "message",
                () ->
                        new MessageFormat("{0,plural,one{# file}other{# files}} it''s", ULocale.US)
                                .format(new Object[] {3}));
        check(
                "measure",
                () ->
                        MeasureFormat.getInstance(ULocale.GERMAN, MeasureFormat.FormatWidth.WIDE)
                                .format(new Measure(3, MeasureUnit.HOUR)));
        check(
                "unit usage",
                () ->
                        NumberFormatter.withLocale(ULocale.US)
                                .unit(MeasureUnit.METER)
                                .usage("person-height")
                                .format(1.8));
        check("list", () -> ListFormatter.getInstance(ULocale.ENGLISH).format("a", "b", "c"));
        check(
                "relative date",
                () ->
                        RelativeDateTimeFormatter.getInstance(ULocale.FRENCH)
                                .format(
                                        3,
                                        RelativeDateTimeFormatter.Direction.NEXT,
                                        RelativeDateTimeFormatter.RelativeUnit.DAYS));
        check("Japanese calendar", () -> japaneseDate());
        check(
                "MessageFormat 2",
                () ->
                        MessageFormatter.builder()
                                .setPattern("Hi {$n :number minimumFractionDigits=2}")
                                .setLocale(Locale.US)
                                .build()
                                .formatToString(Map.of("n", 3)));
        check(
                "duration",
                () ->
                        BasicPeriodFormatterService.getInstance()
                                .newDurationFormatterFactory()
                                .getFormatter()
                                .formatDurationFromNow(-3600000L * 5));
        check(
                "spoof",
                () ->
                        new SpoofChecker.Builder()
                                .build()
                                .areConfusable("paypal", "p\u0430yp\u0430l"));
        check(
                "StringPrep",
                () -> StringPrep.getInstance(StringPrep.RFC3920_NODEPREP).prepare("ABC", 0));
        check("character name", () -> UCharacter.getName('a'));
        check("property value", () -> UCharacter.getPropertyValueEnum(UProperty.SCRIPT, "Greek"));
        check("UnicodeSet", () -> new UnicodeSet("[[:script=Greek:]&[:Lu:]]").size());
        check("version", () -> VersionInfo.ICU_VERSION);
    }

    @SuppressWarnings("unchecked")
    private static final Callable<Object>[] SERIALIZABLE =
            new Callable[] {
                () -> new DecimalFormat("#,##0.00;(#)", new DecimalFormatSymbols(ULocale.US)),
                () -> NumberFormat.getCurrencyInstance(ULocale.US),
                () -> DateFormat.getDateInstance(DateFormat.LONG, ULocale.FRANCE),
                () -> new MessageFormat("{0,number} x {1}", ULocale.US),
                () -> Currency.getInstance("EUR"),
                () -> MeasureUnit.METER,
                () -> PluralRules.forLocale(ULocale.US),
                () -> Calendar.getInstance(TimeZone.getTimeZone("UTC"), ULocale.US),
                () -> TimeZone.getTimeZone("Europe/Paris"),
                () -> new ULocale("sr_Latn_RS"),
                () -> DateFormat.Field.MONTH,
                () -> NumberFormat.Field.INTEGER,
                () -> TimeZoneNames.getInstance(ULocale.US),
                () -> MeasureFormat.getInstance(ULocale.US, MeasureFormat.FormatWidth.WIDE),
                () -> new BigDecimal("1.5"),
                () -> DateIntervalFormat.getInstance("yMMMd", ULocale.US)
            };

    private static String describe(Object o) {
        String name = o.getClass().getName();
        if (o instanceof NumberFormat) {
            return name + " " + ((NumberFormat) o).format(-1234.5);
        }
        if (o instanceof Currency || o instanceof MeasureUnit || o instanceof ULocale) {
            return name + " " + o;
        }
        return name;
    }

    private static byte[] serialize(Object o) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream stream = new ObjectOutputStream(bytes)) {
            stream.writeObject(o);
        }
        return bytes.toByteArray();
    }

    private static Object deserialize(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ObjectInputStream stream = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return stream.readObject();
        }
    }

    private static RuleBasedNumberFormat spellout() {
        return new RuleBasedNumberFormat(ULocale.ENGLISH, RuleBasedNumberFormat.SPELLOUT);
    }

    private static Number lenientParse(String text) throws Exception {
        RuleBasedNumberFormat format = spellout();
        format.setLenientParseMode(true);
        return format.parse(text);
    }

    private static String japaneseDate() {
        DateFormat format =
                DateFormat.getDateInstance(DateFormat.FULL, new ULocale("ja_JP@calendar=japanese"));
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(1700000000000L));
    }

    private static String userTransliterator() {
        Transliterator.registerClass("X-My", MyTransliterator.class, null);
        return Transliterator.getInstance("X-My").transliterate("abc");
    }

    /** ICU creates it by reflection. */
    public static class MyTransliterator extends Transliterator {
        public MyTransliterator() {
            super("X-My", null);
        }

        @Override
        protected void handleTransliterate(Replaceable text, Position pos, boolean incremental) {
            pos.start = pos.limit;
        }
    }
}
