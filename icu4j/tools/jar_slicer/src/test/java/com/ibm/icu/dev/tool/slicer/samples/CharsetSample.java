// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer.samples;

import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Does not call ICU directly. The JDK finds the charsets through META-INF/services. */
public class CharsetSample {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        for (String name :
                new String[] {
                    "BOCU-1",
                    "SCSU",
                    "UTF-7",
                    "LMBCS-1",
                    "ibm-1390_P110-2003",
                    "HZ-GB-2312",
                    "IMAP-mailbox-name"
                }) {
            Charset charset = Charset.forName(name);
            byte[] bytes = "aé日".getBytes(charset);
            out.println(charset + " " + bytes.length + " " + new String(bytes, charset));
        }
    }
}
