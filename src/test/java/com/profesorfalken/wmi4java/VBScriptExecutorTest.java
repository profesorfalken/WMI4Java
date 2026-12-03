/*
 * Copyright 2016 Javier Garcia Alonso.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.profesorfalken.wmi4java;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VBScriptExecutorTest {

    private static final File SCRIPT = new File("test.vbs");

    @Test
    public void unicodeOutputIsTheDefault() {
        assertTrue(VBScriptExecutor.shouldUseUnicodeOutput(null));
        assertTrue(VBScriptExecutor.shouldUseUnicodeOutput(""));
        assertTrue(VBScriptExecutor.shouldUseUnicodeOutput("UTF-16"));
        assertTrue(VBScriptExecutor.shouldUseUnicodeOutput("utf-16le"));
        assertFalse(VBScriptExecutor.shouldUseUnicodeOutput("windows-1251"));
    }

    @Test
    public void unicodeCharsetIsUtf16Le() {
        assertEquals(StandardCharsets.UTF_16LE,
                VBScriptExecutor.resolveOutputCharset(null));
        assertEquals(StandardCharsets.UTF_16LE,
                VBScriptExecutor.resolveOutputCharset("UTF-16"));
        assertEquals("windows-1251",
                VBScriptExecutor.resolveOutputCharset("windows-1251").name());
    }

    @Test
    public void unicodeCommandContainsTheCscriptSwitch() {
        List<String> command = VBScriptExecutor.buildCommand(SCRIPT, true);

        assertTrue(command.contains("//U"));
        assertEquals("cscript.exe", command.get(2));
    }

    @Test
    public void legacyCommandDoesNotContainTheCscriptSwitch() {
        List<String> command = VBScriptExecutor.buildCommand(SCRIPT, false);

        assertFalse(command.contains("//U"));
    }

    @Test
    public void byteOrderMarkIsRemoved() {
        assertEquals("Name: value", VBScriptExecutor.stripByteOrderMark("\uFEFFName: value"));
        assertEquals("Name: value", VBScriptExecutor.stripByteOrderMark("Name: value"));
    }

    @Test
    public void executesTrivialScriptOnWindows() throws Exception {
        Assume.assumeTrue(OSDetector.isWindows());

        assertEquals("hello", new VBScriptExecutor().execute("WScript.Echo \"hello\"\r\n"));
    }
}
