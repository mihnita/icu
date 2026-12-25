// © 2016 and later: Unicode, Inc. and others.
// License & terms of use: http://www.unicode.org/copyright.html
/*
 *******************************************************************************
 * Copyright (C) 2013-2015, International Business Machines
 * Corporation and others.  All Rights Reserved.
 *******************************************************************************
 * CollationSettings.java, ported from collationsettings.h/.cpp
 *
 * C++ version created on: 2013feb07
 * created by: Markus W. Scherer
 */

package com.ibm.icu.impl.coll;

import com.ibm.icu.text.Collator;
import java.util.Arrays;

/**
 * Collation settings/options/attributes. These are the values that can be changed via API.
 *
 * <p>Immutable, and therefore freely shareable between collators and threads. The withXyz() methods
 * do not modify this object, they return an instance with the changed value. The array fields are
 * exposed for performance; their contents must never be modified.
 *
 * <p>The fast-Latin values depend on the other settings but are not updated automatically. After
 * changing other settings, call {@link CollationFastLatin#updateSettings}.
 *
 * <p>This differs from C++, where the settings are mutable, reference-counted, and copied on write.
 */
public final class CollationSettings {
    /** Options bit 0: Perform the FCD check on the input text and deliver normalized text. */
    public static final int CHECK_FCD = 1;

    /**
     * Options bit 1: Numeric collation. Also known as CODAN = COllate Digits As Numbers.
     *
     * <p>Treat digit sequences as numbers with CE sequences in numeric order, rather than returning
     * a normal CE for each digit.
     *
     * <p>This bit is also used for indicating that digits are reordered in the fast-Latin code.
     * When the fast-Latin code encounters a digit and this bit is set in the options, it bails out
     * and fallback to the regular collation code.
     */
    public static final int NUMERIC = 2;

    /** "Shifted" alternate handling, see ALTERNATE_MASK. */
    static final int SHIFTED = 4;

    /**
     * Options bits 3..2: Alternate-handling mask. 0 for non-ignorable. Reserve values 8 and 0xc for
     * shift-trimmed and blanked.
     */
    static final int ALTERNATE_MASK = 0xc;

    /** Options bits 6..4: The 3-bit maxVariable value bit field is shifted by this value. */
    static final int MAX_VARIABLE_SHIFT = 4;

    /** maxVariable options bit mask before shifting. */
    static final int MAX_VARIABLE_MASK = 0x70;

    /** Options bit 7: Reserved/unused/0. */
    /** Options bit 8: Sort uppercase first if caseLevel or caseFirst is on. */
    static final int UPPER_FIRST = 0x100;

    /**
     * Options bit 9: Keep the case bits in the tertiary weight (they trump other tertiary values)
     * unless case level is on (when they are *moved* into the separate case level). By default, the
     * case bits are removed from the tertiary weight (ignored).
     *
     * <p>When CASE_FIRST is off, UPPER_FIRST must be off too, corresponding to the tri-value
     * UCOL_CASE_FIRST attribute: UCOL_OFF vs. UCOL_LOWER_FIRST vs. UCOL_UPPER_FIRST.
     */
    public static final int CASE_FIRST = 0x200;

    /**
     * Options bit mask for caseFirst and upperFirst, before shifting. Same value as
     * caseFirst==upperFirst.
     */
    public static final int CASE_FIRST_AND_UPPER_MASK = CASE_FIRST | UPPER_FIRST;

    /** Options bit 10: Insert the case level between the secondary and tertiary levels. */
    public static final int CASE_LEVEL = 0x400;

    /** Options bit 11: Compare secondary weights backwards. ("French secondary") */
    public static final int BACKWARD_SECONDARY = 0x800;

    /**
     * Options bits 15..12: The 4-bit strength value bit field is shifted by this value. It is the
     * top used bit field in the options. (No need to mask after shifting.)
     */
    static final int STRENGTH_SHIFT = 12;

    /** Strength options bit mask before shifting. */
    static final int STRENGTH_MASK = 0xf000;

    /** maxVariable values */
    static final int MAX_VAR_SPACE = 0;

    static final int MAX_VAR_PUNCT = 1;
    static final int MAX_VAR_SYMBOL = 2;
    static final int MAX_VAR_CURRENCY = 3;

    private static final int[] EMPTY_INT_ARRAY = new int[0];

    /** Initial settings, before loading or building any data. */
    static final CollationSettings INITIAL =
            new CollationSettings(
                    (Collator.TERTIARY << STRENGTH_SHIFT) // DEFAULT_STRENGTH
                            | (MAX_VAR_PUNCT << MAX_VARIABLE_SHIFT),
                    0,
                    null,
                    0,
                    null,
                    EMPTY_INT_ARRAY,
                    -1,
                    new char[0x180]);

    /** Does not copy the arrays. The caller must abandon them, or at least never modify them. */
    private CollationSettings(
            int options,
            long variableTop,
            byte[] reorderTable,
            long minHighNoReorder,
            long[] reorderRanges,
            int[] reorderCodes,
            int fastLatinOptions,
            char[] fastLatinPrimaries) {
        this.options = options;
        this.variableTop = variableTop;
        this.reorderTable = reorderTable;
        this.minHighNoReorder = minHighNoReorder;
        this.reorderRanges = reorderRanges;
        this.reorderCodes = reorderCodes;
        this.fastLatinOptions = fastLatinOptions;
        this.fastLatinPrimaries = fastLatinPrimaries;
    }

    /** Returns settings with all of the options bits replaced. */
    CollationSettings withOptions(int newOptions) {
        if (newOptions == options) {
            return this;
        }
        return new CollationSettings(
                newOptions,
                variableTop,
                reorderTable,
                minHighNoReorder,
                reorderRanges,
                reorderCodes,
                fastLatinOptions,
                fastLatinPrimaries);
    }

    public CollationSettings withVariableTop(long newVariableTop) {
        if (newVariableTop == variableTop) {
            return this;
        }
        return new CollationSettings(
                options,
                newVariableTop,
                reorderTable,
                minHighNoReorder,
                reorderRanges,
                reorderCodes,
                fastLatinOptions,
                fastLatinPrimaries);
    }

    /** Does not copy the arrays. */
    private CollationSettings withReorderArrays(
            byte[] newTable, long newMinHighNoReorder, long[] newRanges, int[] newCodes) {
        assert (newCodes.length == 0) == (newTable == null);
        return new CollationSettings(
                options,
                variableTop,
                newTable,
                newMinHighNoReorder,
                newRanges,
                newCodes,
                fastLatinOptions,
                fastLatinPrimaries);
    }

    /**
     * Returns settings with the values computed by {@link CollationFastLatin#getOptions}. Does not
     * copy the primaries array; the caller must not modify it any more.
     */
    CollationSettings withFastLatin(int newFastLatinOptions, char[] newFastLatinPrimaries) {
        assert newFastLatinPrimaries.length == fastLatinPrimaries.length;
        return new CollationSettings(
                options,
                variableTop,
                reorderTable,
                minHighNoReorder,
                reorderRanges,
                reorderCodes,
                newFastLatinOptions,
                newFastLatinPrimaries);
    }

    @Override
    public boolean equals(Object other) {
        if (other == null) {
            return false;
        }
        if (!this.getClass().equals(other.getClass())) {
            return false;
        }
        CollationSettings o = (CollationSettings) other;
        if (options != o.options) {
            return false;
        }
        if ((options & ALTERNATE_MASK) != 0 && variableTop != o.variableTop) {
            return false;
        }
        if (!Arrays.equals(reorderCodes, o.reorderCodes)) {
            return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        int h = options << 8;
        if ((options & ALTERNATE_MASK) != 0) {
            h ^= variableTop;
        }
        h ^= reorderCodes.length;
        for (int i = 0; i < reorderCodes.length; ++i) {
            h ^= (reorderCodes[i] << i);
        }
        return h;
    }

    public CollationSettings withoutReordering() {
        // When we turn off reordering, we want to set a null permutation
        // rather than a no-op permutation.
        return hasReordering() ? withReorderArrays(null, 0, null, EMPTY_INT_ARRAY) : this;
    }

    /** Like withReordering() but uses the precomputed ranges and table if they are usable. */
    CollationSettings withAliasedReordering(
            CollationData data, int[] codesAndRanges, int codesLength, byte[] table) {
        int[] codes;
        if (codesLength == codesAndRanges.length) {
            codes = codesAndRanges;
        } else {
            codes = Arrays.copyOf(codesAndRanges, codesLength);
        }
        int rangesStart = codesLength;
        int rangesLimit = codesAndRanges.length;
        int rangesLength = rangesLimit - rangesStart;
        if (table != null
                && (rangesLength == 0
                        ? !reorderTableHasSplitBytes(table)
                        : rangesLength >= 2
                                &&
                                // The first offset must be 0. The last offset must not be 0.
                                (codesAndRanges[rangesStart] & 0xffff) == 0
                                && (codesAndRanges[rangesLimit - 1] & 0xffff) != 0)) {
            // Drop ranges before the first split byte. They are reordered by the table.
            // This then speeds up reordering of the remaining ranges.
            int firstSplitByteRangeIndex = rangesStart;
            while (firstSplitByteRangeIndex < rangesLimit
                    && (codesAndRanges[firstSplitByteRangeIndex] & 0xff0000) == 0) {
                // The second byte of the primary limit is 0.
                ++firstSplitByteRangeIndex;
            }
            if (firstSplitByteRangeIndex == rangesLimit) {
                assert (!reorderTableHasSplitBytes(table));
                return withReorderArrays(table, 0, null, codes);
            }
            assert (table[codesAndRanges[firstSplitByteRangeIndex] >>> 24] == 0);
            return withReorderArrays(
                    table,
                    codesAndRanges[rangesLimit - 1] & 0xffff0000L,
                    makeReorderRanges(codesAndRanges, firstSplitByteRangeIndex, rangesLimit),
                    codes);
        }
        // Regenerate missing data.
        return withReordering(data, codes);
    }

    /**
     * Returns settings with the given reordering. Does not copy the codes array; the caller must
     * not modify it any more.
     */
    public CollationSettings withReordering(CollationData data, int[] codes) {
        if (codes.length == 0 || (codes.length == 1 && codes[0] == Collator.ReorderCodes.NONE)) {
            return withoutReordering();
        }
        UVector32 rangesList = new UVector32();
        data.makeReorderRanges(codes, rangesList);
        int rangesLength = rangesList.size();
        if (rangesLength == 0) {
            return withoutReordering();
        }
        int[] ranges = rangesList.getBuffer();
        // ranges[] contains at least two (limit, offset) pairs.
        // The first offset must be 0. The last offset must not be 0.
        // Separators (at the low end) and trailing weights (at the high end)
        // are never reordered.
        assert (rangesLength >= 2);
        assert ((ranges[0] & 0xffff) == 0 && (ranges[rangesLength - 1] & 0xffff) != 0);
        long newMinHighNoReorder = ranges[rangesLength - 1] & 0xffff0000L;

        // Write the lead byte permutation table.
        // Set a 0 for each lead byte that has a range boundary in the middle.
        byte[] table = new byte[256];
        int b = 0;
        int firstSplitByteRangeIndex = -1;
        for (int i = 0; i < rangesLength; ++i) {
            int pair = ranges[i];
            int limit1 = pair >>> 24;
            while (b < limit1) {
                table[b] = (byte) (b + pair);
                ++b;
            }
            // Check the second byte of the limit.
            if ((pair & 0xff0000) != 0) {
                table[limit1] = 0;
                b = limit1 + 1;
                if (firstSplitByteRangeIndex < 0) {
                    firstSplitByteRangeIndex = i;
                }
            }
        }
        while (b <= 0xff) {
            table[b] = (byte) b;
            ++b;
        }
        // If there are no split bytes, then
        // the lead byte permutation table alone suffices for reordering.
        // Otherwise remove the ranges below the first split byte.
        long[] newRanges =
                firstSplitByteRangeIndex < 0
                        ? null
                        : makeReorderRanges(ranges, firstSplitByteRangeIndex, rangesLength);
        return withReorderArrays(table, newMinHighNoReorder, newRanges, codes);
    }

    private static long[] makeReorderRanges(int[] ranges, int start, int limit) {
        long[] result = new long[limit - start];
        for (int i = 0; i < result.length; ++i) {
            result[i] = ranges[start + i] & 0xffffffffL;
        }
        return result;
    }

    public CollationSettings withReorderingFrom(CollationSettings other) {
        if (!other.hasReordering()) {
            return withoutReordering();
        }
        return withReorderArrays(
                other.reorderTable,
                other.minHighNoReorder,
                other.reorderRanges,
                other.reorderCodes);
    }

    public boolean hasReordering() {
        return reorderTable != null;
    }

    private static boolean reorderTableHasSplitBytes(byte[] table) {
        assert (table[0] == 0);
        for (int i = 1; i < 256; ++i) {
            if (table[i] == 0) {
                return true;
            }
        }
        return false;
    }

    public long reorder(long p) {
        byte b = reorderTable[(int) p >>> 24];
        if (b != 0 || p <= Collation.NO_CE_PRIMARY) {
            return ((b & 0xffL) << 24) | (p & 0xffffff);
        } else {
            return reorderEx(p);
        }
    }

    private long reorderEx(long p) {
        assert minHighNoReorder > 0;
        if (p >= minHighNoReorder) {
            return p;
        }
        // Round up p so that its lower 16 bits are >= any offset bits.
        // Then compare q directly with (limit, offset) pairs.
        long q = p | 0xffff;
        long r;
        int i = 0;
        while (q >= (r = reorderRanges[i])) {
            ++i;
        }
        return p + ((long) (short) r << 24);
    }

    // In C++, we use enums for attributes and their values, with a special value for the default.
    // Combined getter/setter methods handle many attributes.
    // In Java, we have specific methods for getting, changing, and changing-to-default,
    // except that this class uses bits in its own bit set for simple values.

    public CollationSettings withStrength(int value) {
        int noStrength = options & ~STRENGTH_MASK;
        switch (value) {
            case Collator.PRIMARY:
            case Collator.SECONDARY:
            case Collator.TERTIARY:
            case Collator.QUATERNARY:
            case Collator.IDENTICAL:
                return withOptions(noStrength | (value << STRENGTH_SHIFT));
            default:
                throw new IllegalArgumentException("illegal strength value " + value);
        }
    }

    public CollationSettings withStrengthDefault(int defaultOptions) {
        int noStrength = options & ~STRENGTH_MASK;
        return withOptions(noStrength | (defaultOptions & STRENGTH_MASK));
    }

    static int getStrength(int options) {
        return options >> STRENGTH_SHIFT;
    }

    public int getStrength() {
        return getStrength(options);
    }

    /** Returns settings with the options bit set or cleared for an on/off attribute. */
    public CollationSettings withFlag(int bit, boolean value) {
        return withOptions(value ? (options | bit) : (options & ~bit));
    }

    public CollationSettings withFlagDefault(int bit, int defaultOptions) {
        return withOptions((options & ~bit) | (defaultOptions & bit));
    }

    public boolean getFlag(int bit) {
        return (options & bit) != 0;
    }

    public CollationSettings withCaseFirst(int value) {
        assert value == 0 || value == CASE_FIRST || value == CASE_FIRST_AND_UPPER_MASK;
        int noCaseFirst = options & ~CASE_FIRST_AND_UPPER_MASK;
        return withOptions(noCaseFirst | value);
    }

    public CollationSettings withCaseFirstDefault(int defaultOptions) {
        int noCaseFirst = options & ~CASE_FIRST_AND_UPPER_MASK;
        return withOptions(noCaseFirst | (defaultOptions & CASE_FIRST_AND_UPPER_MASK));
    }

    public int getCaseFirst() {
        return options & CASE_FIRST_AND_UPPER_MASK;
    }

    public CollationSettings withAlternateHandlingShifted(boolean value) {
        int noAlternate = options & ~ALTERNATE_MASK;
        return withOptions(value ? (noAlternate | SHIFTED) : noAlternate);
    }

    public CollationSettings withAlternateHandlingDefault(int defaultOptions) {
        int noAlternate = options & ~ALTERNATE_MASK;
        return withOptions(noAlternate | (defaultOptions & ALTERNATE_MASK));
    }

    public boolean getAlternateHandling() {
        return (options & ALTERNATE_MASK) != 0;
    }

    public CollationSettings withMaxVariable(int value, int defaultOptions) {
        int noMax = options & ~MAX_VARIABLE_MASK;
        switch (value) {
            case MAX_VAR_SPACE:
            case MAX_VAR_PUNCT:
            case MAX_VAR_SYMBOL:
            case MAX_VAR_CURRENCY:
                return withOptions(noMax | (value << MAX_VARIABLE_SHIFT));
            case -1:
                return withOptions(noMax | (defaultOptions & MAX_VARIABLE_MASK));
            default:
                throw new IllegalArgumentException("illegal maxVariable value " + value);
        }
    }

    public int getMaxVariable() {
        return (options & MAX_VARIABLE_MASK) >> MAX_VARIABLE_SHIFT;
    }

    /** Include case bits in the tertiary level if caseLevel=off and caseFirst!=off. */
    static boolean isTertiaryWithCaseBits(int options) {
        return (options & (CASE_LEVEL | CASE_FIRST)) == CASE_FIRST;
    }

    static int getTertiaryMask(int options) {
        // Remove the case bits from the tertiary weight when caseLevel is on or caseFirst is off.
        return isTertiaryWithCaseBits(options)
                ? Collation.CASE_AND_TERTIARY_MASK
                : Collation.ONLY_TERTIARY_MASK;
    }

    static boolean sortsTertiaryUpperCaseFirst(int options) {
        // On tertiary level, consider case bits and sort uppercase first
        // if caseLevel is off and caseFirst==upperFirst.
        return (options & (CASE_LEVEL | CASE_FIRST_AND_UPPER_MASK)) == CASE_FIRST_AND_UPPER_MASK;
    }

    public boolean dontCheckFCD() {
        return (options & CHECK_FCD) == 0;
    }

    boolean hasBackwardSecondary() {
        return (options & BACKWARD_SECONDARY) != 0;
    }

    public boolean isNumeric() {
        return (options & NUMERIC) != 0;
    }

    /** CHECK_FCD etc. */
    public final int options;

    /** Variable-top primary weight. */
    public final long variableTop;

    /**
     * 256-byte table for reordering permutation of primary lead bytes; null if no reordering. A 0
     * entry at a non-zero index means that the primary lead byte is "split" (there are different
     * offsets for primaries that share that lead byte) and the reordering offset must be determined
     * via the reorderRanges.
     */
    public final byte[] reorderTable;

    /** Limit of last reordered range. 0 if no reordering or no split bytes. */
    final long minHighNoReorder;

    /**
     * Primary-weight ranges for script reordering, to be used by reorder(p) for split-reordered
     * primary lead bytes.
     *
     * <p>Each entry is a (limit, offset) pair. The upper 16 bits of the entry are the upper 16 bits
     * of the exclusive primary limit of a range. Primaries between the previous limit and this one
     * have their lead bytes modified by the signed offset (-0xff..+0xff) stored in the lower 16
     * bits.
     *
     * <p>CollationData.makeReorderRanges() writes a full list where the first range (at least for
     * terminators and separators) has a 0 offset. The last range has a non-zero offset.
     * minHighNoReorder is set to the limit of that last range.
     *
     * <p>In the settings object, the initial ranges before the first split lead byte are omitted
     * for efficiency; they are handled by reorder(p) via the reorderTable. If there are no
     * split-reordered lead bytes, then no ranges are needed.
     */
    final long[] reorderRanges;

    /** Array of reorder codes; ignored if length == 0. */
    public final int[] reorderCodes;

    // Note: In C++, we keep a memory block around for the reorder codes,
    // the ranges, and the permutation table,
    // and modify them for new codes.
    // In Java, we simply copy references and then never modify the array contents.
    // The caller must abandon the arrays.
    // Reorder codes from the public setter API must be cloned.

    /** Options for CollationFastLatin. Negative if disabled. */
    public final int fastLatinOptions;

    // fastLatinPrimaries.length must be equal to CollationFastLatin.LATIN_LIMIT,
    // but we do not import CollationFastLatin to reduce circular dependencies.
    public final char[] fastLatinPrimaries;
}
