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

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Integration tests that require a real Windows WMI implementation.
 *
 * @author Javier Garcia Alonso
 */
public class WMI4JavaTest {

    @Test
    public void testWMIClassList() {
        Assume.assumeTrue(OSDetector.isWindows());

        WMI4Java wmi4java = WMI4Java.get();

        List<String> wmiClassesList = wmi4java.listClasses();
        assertFalse("Returned WMI classes list is empty", wmiClassesList.isEmpty());
        assertTrue("Win32_BaseBoard must be present", wmiClassesList.contains("Win32_BaseBoard"));
        assertFalse("Internal classes must be filtered", wmiClassesList.contains("AspNetStart"));

        List<String> wmiClassesListRootWMI = wmi4java.namespace("root/WMI").listClasses();
        assertFalse("Returned root/WMI classes list is empty", wmiClassesListRootWMI.isEmpty());
        assertFalse(wmiClassesListRootWMI.contains("Win32_BaseBoard"));

        List<String> wmiClassesVBList = wmi4java.VBSEngine()
                .namespace("root/cimv2").listClasses();
        assertFalse("Returned VBS WMI classes list is empty", wmiClassesVBList.isEmpty());
        assertTrue(wmiClassesVBList.contains("Win32_BaseBoard"));
    }

    @Test
    public void testWMIClassPropertiesList() {
        Assume.assumeTrue(OSDetector.isWindows());

        WMI4Java wmi4java = WMI4Java.get();

        List<String> properties = wmi4java.listProperties("Win32_BaseBoard");
        assertFalse("Returned WMI class properties list is empty", properties.isEmpty());
        assertTrue(properties.contains("Version"));
        assertFalse("Internal properties must be filtered", properties.contains("__CLASS"));

        List<String> propertiesVBS = wmi4java.VBSEngine()
                .listProperties("Win32_BaseBoard");
        assertFalse("Returned VBS WMI class properties list is empty", propertiesVBS.isEmpty());
        assertTrue(propertiesVBS.contains("Version"));
        assertFalse(propertiesVBS.contains("__CLASS"));
    }

    @Test
    public void testWMIObject() {
        Assume.assumeTrue(OSDetector.isWindows());

        WMI4Java wmi4java = WMI4Java.get();

        Map<String, String> properties = wmi4java.getWMIObject("Win32_BaseBoard");
        assertFalse(properties.isEmpty());
        assertNotNull(properties.get("Name"));
        assertNotNull(properties.get("Manufacturer"));

        Map<String, String> propertiesVBS = wmi4java.VBSEngine()
                .getWMIObject("Win32_BaseBoard");
        assertFalse(propertiesVBS.isEmpty());
        assertNotNull(propertiesVBS.get("Name"));
        assertNotNull(propertiesVBS.get("Manufacturer"));

        assertEquals(properties.get("Description"), propertiesVBS.get("Description"));
    }

    @Test
    public void testWMIObjectList() {
        Assume.assumeTrue(OSDetector.isWindows());

        List<Map<String, String>> powerShellObjects = WMI4Java.get()
                .properties(Arrays.asList("Name", "ProcessId"))
                .getWMIObjectList(WMIClass.WIN32_PROCESS);
        assertFalse(powerShellObjects.isEmpty());
        assertNotNull(powerShellObjects.get(0).get("Name"));
        assertNotNull(powerShellObjects.get(0).get("ProcessId"));

        List<Map<String, String>> vbsObjects = WMI4Java.get().VBSEngine()
                .properties(Arrays.asList("Name", "ProcessId"))
                .getWMIObjectList(WMIClass.WIN32_PROCESS);
        assertFalse(vbsObjects.isEmpty());
        assertNotNull(vbsObjects.get(0).get("Name"));
        assertNotNull(vbsObjects.get(0).get("ProcessId"));
    }

    @Test
    public void testQueryWMIObject() {
        Assume.assumeTrue(OSDetector.isWindows());

        String queryResultPS = WMI4Java.get().PowerShellEngine()
                .filters(Arrays.asList("$_.Name -eq \"svchost.exe\""))
                .properties(Arrays.asList("Name", "CommandLine", "ProcessId"))
                .getRawWMIObjectOutput(WMIClass.WIN32_PROCESS);
        assertNotNull(queryResultPS);
        assertFalse(queryResultPS.isEmpty());

        String queryResultVBS = WMI4Java.get().VBSEngine()
                .filters(Arrays.asList("Name = 'svchost.exe'"))
                .properties(Arrays.asList("Name", "CommandLine", "ProcessId"))
                .getRawWMIObjectOutput(WMIClass.WIN32_PROCESS);
        assertNotNull(queryResultVBS);
        assertFalse(queryResultVBS.isEmpty());

        String[] queryResultPSLines = queryResultPS.split("\\r?\\n");
        String[] queryResultVBSLines = queryResultVBS.split("\\r?\\n");

        assertEquals(
                queryResultPSLines[0].replaceAll("\\s+", ""),
                queryResultVBSLines[0].replaceAll("\\s+", ""));
    }
}
