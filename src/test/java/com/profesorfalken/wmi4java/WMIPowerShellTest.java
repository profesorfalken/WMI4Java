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

import static org.junit.Assert.assertTrue;

public class WMIPowerShellTest {

    @Test
    public void listClassesCommandUsesNamespaceComputerAndSimpleOutput() {
        String command = WMIPowerShell.buildListClassesCommand("root/WMI", "remote-host");

        assertTrue(command.contains("-Namespace root/WMI"));
        assertTrue(command.contains("-ComputerName remote-host"));
        assertTrue(command.contains("-List"));
        assertTrue(command.contains("Select-Object -ExpandProperty Name"));
        assertTrue(command.contains("Sort-Object"));
    }

    @Test
    public void queryCommandFiltersBeforeSelectingProperties() {
        String command = WMIPowerShell.buildQueryCommand(
                "Win32_Process",
                Arrays.asList("Name"),
                Arrays.asList("$_.Name -eq \"java.exe\""),
                "root/cimv2",
                ".");

        int filterIndex = command.indexOf("Where-Object");
        int selectIndex = command.indexOf("Select-Object Name");

        assertTrue(filterIndex >= 0);
        assertTrue(selectIndex > filterIndex);
        assertTrue(command.contains("Format-List *"));
        assertTrue(command.contains("Out-String -Width 8192"));
    }

    @Test
    public void listObjectCommandUsesWideOutput() {
        String command = WMIPowerShell.buildListObjectCommand(
                "Win32_BaseBoard", "root/cimv2", ".");

        assertTrue(command.contains("Format-List *"));
        assertTrue(command.contains("Out-String -Width 8192"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidClassIsRejected() {
        WMIPowerShell.buildListObjectCommand("Win32_Process; Remove-Item C:\\", "root/cimv2", ".");
    }

    @Test(expected = IllegalArgumentException.class)
    public void multilineFilterIsRejected() {
        WMIPowerShell.buildQueryCommand("Win32_Process", Arrays.asList("Name"),
                Arrays.asList("$_.Name -eq \"java.exe\"\nRemove-Item C:\\"), "root/cimv2", ".");
    }

    @Test
    public void listPropertiesCommandUsesGetMemberNames() {
        String command = WMIPowerShell.buildListPropertiesCommand(
                "Win32_BaseBoard", "root/cimv2", ".");

        assertTrue(command.contains("Get-WMIObject Win32_BaseBoard"));
        assertTrue(command.contains("Get-Member"));
        assertTrue(command.contains("Select-Object -ExpandProperty Name"));
    }
}
