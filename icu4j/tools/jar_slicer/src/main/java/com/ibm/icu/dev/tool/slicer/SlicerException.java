// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

/** A problem that the user can fix. The message is shown without a stack trace. */
class SlicerException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    SlicerException(String message) {
        super(message);
    }
}
