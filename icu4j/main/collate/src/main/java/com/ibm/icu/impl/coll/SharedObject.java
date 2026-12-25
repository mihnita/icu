// © 2016 and later: Unicode, Inc. and others.
// License & terms of use: http://www.unicode.org/copyright.html
/*
 *******************************************************************************
 * Copyright (C) 2013-2014, International Business Machines
 * Corporation and others.  All Rights Reserved.
 *******************************************************************************
 * SharedObject.java, ported from sharedobject.h/.cpp
 *
 * C++ version created on: 2013dec19
 * created by: Markus W. Scherer
 */

package com.ibm.icu.impl.coll;

import com.ibm.icu.util.ICUCloneNotSupportedException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Base class for shared, reference-counted, copy-on-write objects. Java subclasses are mutable and
 * must implement clone().
 *
 * <p>In C++, the SharedObject base class is used for both memory and ownership management. In Java,
 * memory management is entirely up to the garbage collector, and the reference counter is only used
 * to decide whether a {@link Reference} may modify its referent in place.
 *
 * <p>The reference counter is <em>conservative</em>: it is incremented whenever a new {@link
 * Reference} starts sharing the object, and decremented only when a {@link Reference} switches to
 * its own copy in {@link Reference#copyOnWrite()}. It is <em>not</em> decremented when a {@link
 * Reference} becomes unreachable; there is deliberately no finalizer, Cleaner or other
 * garbage-collector hook. The counter is therefore an upper bound of the number of live references.
 * An over-count is always safe: at worst {@link Reference#copyOnWrite()} makes one clone that was
 * not strictly necessary. It never causes an object that is still shared to be modified.
 *
 * <p>Usage:
 *
 * <pre>
 * class S extends SharedObject {
 *     public clone() { ... }
 * }
 *
 * class U {
 *     // For read-only access, use s.readOnly().
 *     // For writable access, use S ownedS = s.copyOnWrite();
 *     private SharedObject.Reference&lt;S&gt; s;
 *     // Returns a writable version of s.
 *     // If s is not shared, then s itself is returned.
 *     // If s may be shared, then s is replaced with a clone,
 *     // and that is returned.
 *     private S getOwnedS() {
 *         return s.copyOnWrite();
 *     }
 *     public U clone() {
 *         ...
 *         c.s = s.clone();
 *         ...
 *     }
 * }
 * </pre>
 *
 * <p>TODO: Consider making CollationSettings (the only subclass) immutable, with setters producing
 * new instances. That would remove the need for reference counting altogether.
 */
public class SharedObject implements Cloneable {
    /** Similar to a smart pointer, basically a port of the static methods of C++ SharedObject. */
    public static final class Reference<T extends SharedObject> implements Cloneable {
        private T ref;

        public Reference(T r) {
            ref = r;
            if (r != null) {
                r.addRef();
            }
        }

        /** Returns a new Reference sharing the same referent. */
        @SuppressWarnings("unchecked")
        @Override
        public Reference<T> clone() {
            Reference<T> c;
            try {
                c = (Reference<T>) super.clone();
            } catch (CloneNotSupportedException e) {
                // Should never happen.
                throw new ICUCloneNotSupportedException(e);
            }
            if (ref != null) {
                ref.addRef();
            }
            return c;
        }

        public T readOnly() {
            return ref;
        }

        /**
         * Returns a writable version of the referent. If this is the only reference, then the
         * referent itself is returned. If the referent may be shared, then it is replaced with a
         * clone owned by this reference, and that is returned.
         */
        public T copyOnWrite() {
            T r = ref;
            if (r.getRefCount() <= 1) {
                return r;
            }
            @SuppressWarnings("unchecked")
            T r2 = (T) r.clone();
            r.removeRef();
            ref = r2;
            r2.addRef();
            return r2;
        }
    }

    /** Initializes refCount to 0. */
    public SharedObject() {}

    /** Initializes refCount to 0. */
    @Override
    public SharedObject clone() {
        SharedObject c;
        try {
            c = (SharedObject) super.clone();
        } catch (CloneNotSupportedException e) {
            // Should never happen.
            throw new ICUCloneNotSupportedException(e);
        }
        c.refCount = new AtomicInteger();
        return c;
    }

    /** Increments the number of references to this object. Thread-safe. */
    public final void addRef() {
        refCount.incrementAndGet();
    }

    /**
     * Decrements the number of references to this object. Thread-safe. Deletion in Java is up to
     * the garbage collector.
     */
    public final void removeRef() {
        refCount.decrementAndGet();
    }

    /**
     * Returns the reference counter. This is an upper bound of the number of live references (see
     * the class documentation). Thread-safe.
     */
    public final int getRefCount() {
        return refCount.get();
    }

    private AtomicInteger refCount = new AtomicInteger();
}
