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

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WMIVBScriptTest {

    @Test
    public void listClassesEchoesEachClassOutsideTheQualifierLoop() {
        CapturingExecutor executor = new CapturingExecutor();
        WMIVBScript script = new WMIVBScript(executor);

        script.listClasses("root/cimv2", ".");

        assertEquals(1, executor.scripts.size());
        String generated = executor.scripts.get(0);
        assertFalse(generated.contains("Qualifiers_"));
        assertEquals(1, countOccurrences(generated, "WScript.Echo objClass.Path_.Class"));
    }

    @Test
    public void querySelectsRequestedPropertiesAndFilters() {
        CapturingExecutor executor = new CapturingExecutor();
        executor.outputs.add("Name: java.exe\n\n");
        WMIVBScript script = new WMIVBScript(executor);

        script.queryObject("Win32_Process",
                Arrays.asList("Name", "CommandLine"),
                Arrays.asList("Name = 'java.exe'"),
                "root/cimv2", ".");

        String generated = executor.scripts.get(0);
        assertTrue(generated.contains("Select Name, CommandLine from Win32_Process"));
        assertTrue(generated.contains("where Name = 'java.exe'"));
        assertTrue(generated.contains("IsArray(element.Name)"));
        assertTrue(generated.contains("WScript.Echo \"\""));
    }

    @Test
    public void queryWithoutPropertiesResolvesThemFirst() {
        CapturingExecutor executor = new CapturingExecutor();
        executor.outputs.add("Name\nCommandLine\n");
        executor.outputs.add("Name: java.exe\n\n");
        WMIVBScript script = new WMIVBScript(executor);

        script.queryObject("Win32_Process", null, null, "root/cimv2", ".");

        assertEquals(2, executor.scripts.size());
        assertTrue(executor.scripts.get(0).contains("objWMIService.Properties_"));
        assertTrue(executor.scripts.get(1).contains("Select Name, CommandLine from Win32_Process"));
    }

    @Test
    public void invalidIdentifiersAreRejected() {
        CapturingExecutor executor = new CapturingExecutor();
        WMIVBScript script = new WMIVBScript(executor);

        assertRejected(new Runnable() {
            public void run() {
                WMIVBScript.buildListPropertiesScript("Win32_Process; Remove-Item C:\\", ".", ".");
            }
        });
        assertRejected(new Runnable() {
            public void run() {
                WMIVBScript.buildQueryScript("Win32_Process",
                        Arrays.asList("Name; Remove-Item C:\\"), null, "root/cimv2", ".");
            }
        });
        assertRejected(new Runnable() {
            public void run() {
                WMIVBScript.buildQueryScript("Win32_Process", Arrays.asList("Name"),
                        Arrays.asList("Name = \"java.exe\""), "root/cimv2", ".");
            }
        });
        assertFalse(executor.scripts.iterator().hasNext());
    }

    @Test
    public void listPropertiesScriptUsesTheRequestedClass() {
        String generated = WMIVBScript.buildListPropertiesScript(
                "Win32_BaseBoard", "root/cimv2", ".");

        assertTrue(generated.contains("root/cimv2:Win32_BaseBoard"));
        assertTrue(generated.contains("objWMIService.Properties_"));
    }

    private static void assertRejected(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static final class CapturingExecutor implements ScriptExecutor {

        private final List<String> scripts = new ArrayList<String>();
        private final List<String> outputs = new ArrayList<String>();
        private int nextOutput = 0;

        public String execute(String script) {
            scripts.add(script);
            if (outputs.isEmpty()) {
                return "";
            }
            int index = Math.min(nextOutput, outputs.size() - 1);
            nextOutput++;
            return outputs.get(index);
        }
    }
}
