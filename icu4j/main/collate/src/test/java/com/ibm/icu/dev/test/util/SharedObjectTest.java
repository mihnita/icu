// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: http://www.unicode.org/copyright.html
package com.ibm.icu.dev.test.util;

import com.ibm.icu.dev.test.TestFmwk;
import com.ibm.icu.impl.coll.SharedObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class SharedObjectTest extends TestFmwk {
    static class MySharedObject extends SharedObject {
        private int value;

        MySharedObject(int value) {
            this.value = value;
        }

        void setValue(int value) {
            this.value = value;
        }

        int getValue() {
            return value;
        }
    }

    @Test
    public void testClone() {
        MySharedObject so = new MySharedObject(0);
        SharedObject.Reference<MySharedObject> ref1 = new SharedObject.Reference<>(so);
        SharedObject.Reference<MySharedObject> ref2 = ref1.clone();
        assertSame(
                "Cloned reference should refer the same SharedObject",
                ref1.readOnly(),
                ref2.readOnly());
        assertEquals("Shared object's count should be 2", 2, so.getRefCount());

        // Copy-on-write through the cloned reference separates the objects.
        MySharedObject copy = ref2.copyOnWrite();
        assertNotSame("Clone should now refer to its own copy", so, copy);
        assertSame("Clone should refer to the copy", copy, ref2.readOnly());
        assertSame("Original reference should still refer to so", so, ref1.readOnly());
        copy.setValue(1);
        assertEquals("Original object should be unchanged", 0, ref1.readOnly().getValue());
        assertEquals("Copy should have the new value", 1, ref2.readOnly().getValue());

        // Separating decrements the original's count (deterministically, not via GC).
        assertEquals("Original's count should drop to 1", 1, so.getRefCount());
        assertEquals("Copy's count should be 1", 1, copy.getRefCount());
    }

    @Test
    public void testCopyOnWriteSingleReferrer() {
        MySharedObject so = new MySharedObject(0);
        SharedObject.Reference<MySharedObject> ref = new SharedObject.Reference<>(so);
        assertEquals("Reference count should be 1", 1, so.getRefCount());
        assertEquals("Referent object's value should be 0", 0, ref.readOnly().getValue());
        // copyOnWrite() reuses the original object if there is only one referrer.
        MySharedObject copy = ref.copyOnWrite();
        copy.setValue(1);
        assertEquals("Reference count should be still 1", 1, so.getRefCount());
        assertEquals("Original object value should be changed to 1", 1, so.getValue());
    }

    @Test
    public void testCopyOnWriteMultipleReferrer() {
        MySharedObject so = new MySharedObject(0);
        // First referrer
        SharedObject.Reference<MySharedObject> ref1 = new SharedObject.Reference<>(so);
        assertEquals("Referent object's value should be 0 (ref1)", 0, ref1.readOnly().getValue());
        // Second referrer
        SharedObject.Reference<MySharedObject> ref2 = new SharedObject.Reference<>(so);
        assertEquals("Referent object's value should be 0 (ref2)", 0, ref2.readOnly().getValue());

        assertEquals("Reference count should be 2", 2, so.getRefCount());

        // copyOnWrite() creates a new shared object if there are multiple referrers
        MySharedObject copy = ref1.copyOnWrite();
        copy.setValue(1);

        assertEquals(
                "Reference count of original object should be changed to 1", 1, so.getRefCount());
        assertEquals("Reference count of copy should be 1", 1, copy.getRefCount());

        assertEquals("Shared object's value should be updated to 1", 1, copy.getValue());
        assertEquals(
                "Shared object referenced by ref1 should be updated to 1",
                1,
                ref1.readOnly().getValue());
        assertEquals("Original object value should be stil 0", 0, so.getValue());
    }

    @Test
    public void testCloneIncrementsRefCount() {
        MySharedObject so = new MySharedObject(0);
        SharedObject.Reference<MySharedObject> ref1 = new SharedObject.Reference<>(so);
        assertEquals("Reference count should be 1", 1, so.getRefCount());
        SharedObject.Reference<MySharedObject> ref2 = ref1.clone();
        assertEquals("Reference count should be 2 after clone", 2, so.getRefCount());
        SharedObject.Reference<MySharedObject> ref3 = ref2.clone();
        assertEquals("Reference count should be 3 after second clone", 3, so.getRefCount());
        assertEquals("ref3 should refer to the same object", so, ref3.readOnly());
    }

    @Test
    public void testCopyOnWriteDoesNotModifySharedObject() {
        MySharedObject so = new MySharedObject(0);
        SharedObject.Reference<MySharedObject> ref1 = new SharedObject.Reference<>(so);
        SharedObject.Reference<MySharedObject> ref2 = ref1.clone();

        // ref2 moves to its own copy, ref1 keeps the original.
        ref2.copyOnWrite().setValue(2);
        assertEquals("ref1 should still see value 0", 0, ref1.readOnly().getValue());
        assertEquals("ref2 should see value 2", 2, ref2.readOnly().getValue());
        assertNotSame("ref1 and ref2 should no longer share", ref1.readOnly(), ref2.readOnly());

        // ref1 is now the sole owner of the original, so it can modify it in place.
        assertEquals("Reference count of original should be 1", 1, so.getRefCount());
        assertSame("Sole owner should modify in place", so, ref1.copyOnWrite());

        // Sharing again (from a reference that was itself a copy-on-write result)
        // must again protect the shared object.
        SharedObject.Reference<MySharedObject> ref3 = ref2.clone();
        ref3.copyOnWrite().setValue(3);
        assertEquals("ref2 should still see value 2", 2, ref2.readOnly().getValue());
        assertEquals("ref3 should see value 3", 3, ref3.readOnly().getValue());
    }

    @Test
    public void testUnreachableReferenceIsConservative() {
        // Without any garbage-collector hook, dropping a Reference does not decrement
        // the counter. The counter is an upper bound: the remaining reference makes one
        // extra copy on the next write, and never modifies an object that may be shared.
        MySharedObject so = new MySharedObject(0);
        SharedObject.Reference<MySharedObject> ref1 = new SharedObject.Reference<>(so);
        SharedObject.Reference<MySharedObject> ref2 = ref1.clone();
        assertEquals("ref2 should share so", so, ref2.readOnly());
        ref2 = null; // Unreachable, but still counted.
        assertEquals("Reference count stays 2 (upper bound)", 2, so.getRefCount());

        MySharedObject owned = ref1.copyOnWrite();
        assertNotSame("Conservative count should lead to a copy", so, owned);
        owned.setValue(1);
        assertEquals("Original object should be unchanged", 0, so.getValue());
        assertEquals("Copy should be owned by ref1 alone", 1, owned.getRefCount());

        // Once ref1 owns its copy, further writes are in place.
        assertSame("Further writes should not copy again", owned, ref1.copyOnWrite());
    }
}
