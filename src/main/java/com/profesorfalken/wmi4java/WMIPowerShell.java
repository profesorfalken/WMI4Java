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

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.profesorfalken.jpowershell.PowerShell;
import com.profesorfalken.jpowershell.PowerShellNotAvailableException;
import com.profesorfalken.jpowershell.PowerShellResponse;

/**
 * WMI stub implementation based on PowerShell (jPowerShell).
 *
 * @author Javier Garcia Alonso
 */
class WMIPowerShell implements WMIStub {

    private static final String NAMESPACE_PARAM = "-Namespace ";
    private static final String COMPUTERNAME_PARAM = "-ComputerName ";
    private static final String GETWMIOBJECT_COMMAND = "Get-WMIObject ";
    private static final String EXCLUDE_INTERNAL_PROPERTIES = " -ExcludeProperty \"_*\"";

    private static final String OUT_STRING_WIDTH = " | Out-String -Width 8192";

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * Maximum time PowerShell may run. Override with the
     * {@code wmi4java.powershellTimeoutMillis} system property.
     */
    private static final long POWERSHELL_TIMEOUT_MILLIS = resolveTimeout();

    @Override
    public String listClasses(String namespace, String computerName) throws WMIException {
        return executeCommand(buildListClassesCommand(namespace, computerName));
    }

    @Override
    public String listProperties(String wmiClass, String namespace, String computerName)
            throws WMIException {
        return executeCommand(buildListPropertiesCommand(wmiClass, namespace, computerName));
    }

    @Override
    public String listObject(String wmiClass, String namespace, String computerName)
            throws WMIException {
        return executeCommand(buildListObjectCommand(wmiClass, namespace, computerName));
    }

    @Override
    public String queryObject(String wmiClass, List<String> wmiProperties,
            List<String> conditions, String namespace, String computerName) throws WMIException {
        return executeCommand(buildQueryCommand(
                wmiClass, wmiProperties, conditions, namespace, computerName));
    }

    static String buildListClassesCommand(String namespace, String computerName) {
        return baseCommand(namespace, computerName)
                + "-List | Select-Object -ExpandProperty Name | Sort-Object";
    }

    static String buildListPropertiesCommand(String wmiClass, String namespace,
            String computerName) {
        return initCommand(wmiClass, namespace, computerName)
                + " | Select-Object *" + EXCLUDE_INTERNAL_PROPERTIES
                + " | Get-Member | Select-Object -ExpandProperty Name";
    }

    static String buildListObjectCommand(String wmiClass, String namespace,
            String computerName) {
        return initCommand(wmiClass, namespace, computerName)
                + " | Select-Object *" + EXCLUDE_INTERNAL_PROPERTIES
                + " | Format-List *" + OUT_STRING_WIDTH;
    }

    static String buildQueryCommand(String wmiClass, List<String> wmiProperties,
            List<String> conditions, String namespace, String computerName) {
        StringBuilder command = new StringBuilder(
                initCommand(wmiClass, namespace, computerName));

        if (conditions != null) {
            for (String condition : conditions) {
                validateCondition(condition);
                command.append(" | Where-Object -FilterScript {")
                        .append(condition).append("}");
            }
        }

        List<String> properties = (wmiProperties == null || wmiProperties.isEmpty())
                ? Collections.singletonList("*") : wmiProperties;

        if (!"*".equals(properties.get(0)) || properties.size() > 1) {
            for (String property : properties) {
                validateIdentifier(property, "WMI property");
            }
        }

        command.append(" | Select-Object ")
                .append(WMI4JavaUtil.join(", ", properties))
                .append(EXCLUDE_INTERNAL_PROPERTIES)
                .append(" | Format-List *")
                .append(OUT_STRING_WIDTH);
        return command.toString();
    }

    private static String executeCommand(String command) throws WMIException {
        try (PowerShell powerShell = PowerShell.openSession()) {
            Map<String, String> config = new HashMap<String, String>();
            config.put("maxWait", String.valueOf(POWERSHELL_TIMEOUT_MILLIS));

            PowerShellResponse response = powerShell.configuration(config)
                    .executeCommand(command);

            if (response.isTimeout()) {
                throw new WMIException("PowerShell command timed out after "
                        + POWERSHELL_TIMEOUT_MILLIS + " ms");
            }
            if (response.isError()) {
                throw new WMIException("WMI operation finished in error: "
                        + response.getCommandOutput());
            }

            return response.getCommandOutput().trim();
        } catch (PowerShellNotAvailableException ex) {
            throw new WMIException(ex.getMessage(), ex);
        }
    }

    private static String baseCommand(String namespace, String computerName) {
        StringBuilder command = new StringBuilder(GETWMIOBJECT_COMMAND);
        appendConnectionOptions(command, namespace, computerName);
        return command.toString();
    }

    private static String initCommand(String wmiClass, String namespace, String computerName) {
        validateIdentifier(wmiClass, "WMI class");
        StringBuilder command = new StringBuilder(GETWMIOBJECT_COMMAND);
        command.append(wmiClass).append(" ");
        appendConnectionOptions(command, namespace, computerName);
        return command.toString();
    }

    private static void appendConnectionOptions(StringBuilder command,
            String namespace, String computerName) {
        if (!"*".equals(namespace)) {
            validateConnectionPart(namespace, "namespace");
            command.append(NAMESPACE_PARAM).append(namespace).append(" ");
        }
        if (computerName != null && !computerName.isEmpty()) {
            validateConnectionPart(computerName, "computerName");
            command.append(COMPUTERNAME_PARAM).append(computerName).append(" ");
        }
    }

    private static void validateConnectionPart(String value, String description) {
        if (value == null || value.indexOf('"') >= 0
                || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException(
                    description + " contains invalid characters: " + value);
        }
    }

    private static void validateIdentifier(String value, String description) {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException(description + " is not a valid WMI identifier: "
                    + value);
        }
    }

    private static void validateCondition(String condition) {
        if (condition == null || condition.trim().isEmpty()) {
            throw new IllegalArgumentException("PowerShell filter must not be empty");
        }
        if (condition.indexOf('\r') >= 0 || condition.indexOf('\n') >= 0) {
            throw new IllegalArgumentException(
                    "PowerShell filter must not contain line breaks: " + condition);
        }
    }

    private static long resolveTimeout() {
        long timeout = Long.getLong("wmi4java.powershellTimeoutMillis", 20000L);
        return timeout > 0 ? timeout : 20000L;
    }
}
