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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WMI4JavaParsingTest {

    @Test
    public void getWMIObjectKeepsValuesWithColons() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.listObjectOutput = "Name: Win32_Process\n"
                + "CommandLine: C:\\Program Files\\app.exe --flag\n"
                + "Path: C:\\a:b\n"
                + "NoSeparator\n";

        WMI4Java wmi = new WMI4Java(stub);
        Map<String, String> properties = wmi.getWMIObject("Win32_Process");

        assertEquals("Win32_Process", properties.get("Name"));
        assertEquals("C:\\Program Files\\app.exe --flag",
                properties.get("CommandLine"));
        assertEquals("C:\\a:b", properties.get("Path"));
        assertFalse(properties.containsKey("NoSeparator"));
    }

    @Test
    public void getWMIObjectListSplitsObjectsByBlankLines() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.listObjectOutput = "Name: one\nValue: 1\n\nName: two\nValue: 2\n";

        WMI4Java wmi = new WMI4Java(stub);
        List<Map<String, String>> objects = wmi.getWMIObjectList("Win32_Process");

        assertEquals(2, objects.size());
        assertEquals("one", objects.get(0).get("Name"));
        assertEquals("1", objects.get(0).get("Value"));
        assertEquals("two", objects.get(1).get("Name"));
        assertEquals("2", objects.get(1).get("Value"));
    }

    @Test
    public void getWMIObjectListReturnsEmptyListForEmptyOutput() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.listObjectOutput = "";

        WMI4Java wmi = new WMI4Java(stub);

        assertTrue(wmi.getWMIObjectList("Win32_Process").isEmpty());
    }

    @Test
    public void listClassesDeduplicatesAndSorts() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.listClassesOutput = "Win32_Process\nWin32_BaseBoard\nWin32_Process\n";

        WMI4Java wmi = new WMI4Java(stub);

        assertEquals(Arrays.asList("Win32_BaseBoard", "Win32_Process"), wmi.listClasses());
    }

    @Test
    public void listPropertiesFiltersInternalAndObjectMethods() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.listPropertiesOutput = "Name\n__CLASS\nEquals\nVersion\n";

        WMI4Java wmi = new WMI4Java(stub);

        assertEquals(Arrays.asList("Name", "Version"), wmi.listProperties("Win32_BaseBoard"));
    }

    @Test
    public void queryObjectReceivesPropertiesAndFilters() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.queryOutput = "Name: java.exe\n";

        WMI4Java wmi = new WMI4Java(stub)
                .properties(Arrays.asList("Name"))
                .filters(Arrays.asList("Name = 'java.exe'"));

        String raw = wmi.getRawWMIObjectOutput("Win32_Process");

        assertEquals("Name: java.exe\n", raw);
        assertEquals(Arrays.asList("Name"), stub.lastProperties);
        assertEquals(Arrays.asList("Name = 'java.exe'"), stub.lastFilters);
        assertNull(stub.lastListObjectClass);
    }

    @Test
    public void listObjectIsUsedWithoutPropertiesOrFilters() {
        FakeWMIStub stub = new FakeWMIStub();
        stub.listObjectOutput = "Name: value\n";

        new WMI4Java(stub).getWMIObject("Win32_Process");

        assertEquals("Win32_Process", stub.lastListObjectClass);
    }

    @Test
    public void invalidConfigurationIsRejected() {
        FakeWMIStub stub = new FakeWMIStub();
        WMI4Java wmi = new WMI4Java(stub);

        assertRejected(new Runnable() {
            public void run() {
                wmi.namespace("");
            }
        });
        assertRejected(new Runnable() {
            public void run() {
                wmi.namespace("root/cimv2\"");
            }
        });
        assertRejected(new Runnable() {
            public void run() {
                wmi.computerName(null);
            }
        });
        assertRejected(new Runnable() {
            public void run() {
                wmi.properties(Collections.singletonList(""));
            }
        });
        assertRejected(new Runnable() {
            public void run() {
                wmi.filters(Collections.singletonList(""));
            }
        });
    }

    private static void assertRejected(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    private static final class FakeWMIStub implements WMIStub {

        private String listClassesOutput = "";
        private String listPropertiesOutput = "";
        private String listObjectOutput = "";
        private String queryOutput = "";
        private String lastListObjectClass;
        private List<String> lastProperties;
        private List<String> lastFilters;

        public String listClasses(String namespace, String computerName) {
            return listClassesOutput;
        }

        public String listProperties(String wmiClass, String namespace, String computerName) {
            return listPropertiesOutput;
        }

        public String listObject(String wmiClass, String namespace, String computerName) {
            this.lastListObjectClass = wmiClass;
            return listObjectOutput;
        }

        public String queryObject(String wmiClass, List<String> wmiProperties,
                List<String> conditions, String namespace, String computerName) {
            this.lastProperties = wmiProperties;
            this.lastFilters = conditions;
            return queryOutput;
        }
    }
}
