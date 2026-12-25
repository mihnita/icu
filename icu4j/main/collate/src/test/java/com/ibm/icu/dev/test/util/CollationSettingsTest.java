// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: http://www.unicode.org/copyright.html
package com.ibm.icu.dev.test.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.ibm.icu.impl.coll.CollationData;
import com.ibm.icu.impl.coll.CollationFastLatin;
import com.ibm.icu.impl.coll.CollationRoot;
import com.ibm.icu.impl.coll.CollationSettings;
import com.ibm.icu.lang.UScript;
import com.ibm.icu.text.Collator;
import com.ibm.icu.text.RuleBasedCollator;
import com.ibm.icu.util.ULocale;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class CollationSettingsTest {
    private static RuleBasedCollator getRootCollator() {
        return (RuleBasedCollator) Collator.getInstance(ULocale.ROOT);
    }

    @Test
    public void testAllFieldsFinal() {
        for (Field field : CollationSettings.class.getDeclaredFields()) {
            if (!field.isSynthetic()) {
                assertTrue(field.getName(), Modifier.isFinal(field.getModifiers()));
            }
        }
    }

    @Test
    public void testWithDoesNotModifyOriginal() {
        CollationData data = CollationRoot.getData();
        CollationSettings original = CollationRoot.getRoot().settings;
        int options = original.options;
        long variableTop = original.variableTop;
        int fastLatinOptions = original.fastLatinOptions;
        char[] fastLatinPrimaries = original.fastLatinPrimaries.clone();

        CollationSettings changed =
                original.withStrength(Collator.PRIMARY)
                        .withFlag(CollationSettings.NUMERIC, true)
                        .withAlternateHandlingShifted(true)
                        .withVariableTop(variableTop + 1)
                        .withReordering(data, new int[] {UScript.GREEK});
        changed = CollationFastLatin.updateSettings(data, changed);

        assertEquals(Collator.PRIMARY, changed.getStrength());
        assertTrue(changed.isNumeric());
        assertTrue(changed.getAlternateHandling());
        assertEquals(variableTop + 1, changed.variableTop);
        assertTrue(changed.hasReordering());
        assertNotEquals(original, changed);

        assertEquals(options, original.options);
        assertEquals(variableTop, original.variableTop);
        assertFalse(original.hasReordering());
        assertEquals(0, original.reorderCodes.length);
        assertEquals(fastLatinOptions, original.fastLatinOptions);
        assertArrayEquals(fastLatinPrimaries, original.fastLatinPrimaries);
    }

    @Test
    public void testNoChangeReturnsSameInstance() {
        CollationSettings settings = CollationRoot.getRoot().settings;
        assertSame(settings, settings.withStrength(settings.getStrength()));
        assertSame(settings, settings.withVariableTop(settings.variableTop));
        assertSame(settings, settings.withoutReordering());
    }

    @Test
    public void testCollatorClonesAreIndependent() throws CloneNotSupportedException {
        RuleBasedCollator original = getRootCollator();
        original.setNumericCollation(true);
        RuleBasedCollator clone = original.clone();
        assertEquals(original, clone);

        // Change the clone.
        clone.setStrength(Collator.PRIMARY);
        clone.setReorderCodes(UScript.GREEK);
        assertEquals(0, clone.compare("a", "A"));
        assertTrue(clone.compare("a", "α") > 0);
        assertTrue(original.compare("a", "A") < 0);
        assertTrue(original.compare("a", "α") < 0);

        // Change the original.
        original.setNumericCollation(false);
        assertTrue(original.compare("a10", "a2") < 0);
        assertTrue(clone.compare("a10", "a2") > 0);

        // Neither affects new instances.
        RuleBasedCollator fresh = getRootCollator();
        assertEquals(Collator.TERTIARY, fresh.getStrength());
        assertFalse(fresh.getNumericCollation());
        assertEquals(0, fresh.getReorderCodes().length);
    }

    @Test
    public void testSetReorderCodesCopiesArgument() {
        RuleBasedCollator collator = getRootCollator();
        int[] codes = {UScript.GREEK};
        collator.setReorderCodes(codes);
        codes[0] = UScript.CYRILLIC;
        assertArrayEquals(new int[] {UScript.GREEK}, collator.getReorderCodes());
    }
}
