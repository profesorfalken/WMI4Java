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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * WMI stub implementation based on VBScript.
 *
 * @author Javier Garcia Alonso
 */
class WMIVBScript implements WMIStub {

    private static final String ROOT_CIMV2 = "root/cimv2";
    private static final String IMPERSONATION_VARIABLE
            = "Set objWMIService=GetObject(\"winmgmts:{impersonationLevel=impersonate}!\\\\";

    private static final String CRLF = "\r\n";

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final ScriptExecutor executor;

    WMIVBScript() {
        this(new VBScriptExecutor());
    }

    WMIVBScript(ScriptExecutor executor) {
        if (executor == null) {
            throw new IllegalArgumentException("executor must not be null");
        }
        this.executor = executor;
    }

    private String executeScript(String script) throws WMIException {
        return executor.execute(script);
    }

    @Override
    public String listClasses(String namespace, String computerName) throws WMIException {
        return executeScript(buildListClassesScript(namespace, computerName));
    }

    @Override
    public String listProperties(String wmiClass, String namespace, String computerName)
            throws WMIException {
        return executeScript(buildListPropertiesScript(wmiClass, namespace, computerName));
    }

    @Override
    public String listObject(String wmiClass, String namespace, String computerName)
            throws WMIException {
        return queryObject(wmiClass, null, null, namespace, computerName);
    }

    @Override
    public String queryObject(String wmiClass, List<String> wmiProperties,
            List<String> conditions, String namespace, String computerName) throws WMIException {
        List<String> usedProperties;
        if (wmiProperties == null || wmiProperties.isEmpty()) {
            usedProperties = findPropertyNames(wmiClass, namespace, computerName);
        } else {
            usedProperties = new ArrayList<String>(wmiProperties);
        }

        return executeScript(buildQueryScript(
                wmiClass, usedProperties, conditions, namespace, computerName));
    }

    /**
     * Builds the script that lists all WMI classes in a namespace.
     *
     * @param namespace WMI namespace
     * @param computerName target computer
     * @return VBScript source
     */
    static String buildListClassesScript(String namespace, String computerName) {
        StringBuilder script = new StringBuilder(200);
        script.append(connection(namespace, computerName));
        script.append("Set colClasses = objWMIService.SubclassesOf()").append(CRLF);
        script.append("For Each objClass in colClasses").append(CRLF);
        script.append("WScript.Echo objClass.Path_.Class").append(CRLF);
        script.append("Next").append(CRLF);
        return script.toString();
    }

    /**
     * Builds the script that lists the properties of a WMI class.
     *
     * @param wmiClass WMI class name
     * @param namespace WMI namespace
     * @param computerName target computer
     * @return VBScript source
     */
    static String buildListPropertiesScript(String wmiClass, String namespace, String computerName) {
        validateIdentifier(wmiClass, "WMI class");
        StringBuilder script = new StringBuilder(200);
        script.append(IMPERSONATION_VARIABLE)
                .append(targetComputer(computerName)).append("/").append(namespaceValue(namespace))
                .append(":").append(wmiClass).append("\")").append(CRLF);
        script.append("For Each objClassProperty In objWMIService.Properties_").append(CRLF);
        script.append("WScript.Echo objClassProperty.Name").append(CRLF);
        script.append("Next").append(CRLF);
        return script.toString();
    }

    /**
     * Builds a WMI query script. The properties are validated to avoid
     * injecting code into the generated VBScript. Conditions are WQL fragments
     * supplied by the caller and must not contain double quotes or newlines.
     *
     * @param wmiClass WMI class name
     * @param wmiProperties properties to retrieve, or empty for all
     * @param conditions WQL conditions to apply
     * @param namespace WMI namespace
     * @param computerName target computer
     * @return VBScript source
     */
    static String buildQueryScript(String wmiClass, List<String> wmiProperties,
            List<String> conditions, String namespace, String computerName) {
        validateIdentifier(wmiClass, "WMI class");

        List<String> properties = wmiProperties == null
                ? Collections.<String>emptyList() : wmiProperties;
        for (String property : properties) {
            validateIdentifier(property, "WMI property");
        }

        List<String> validConditions = new ArrayList<String>();
        if (conditions != null) {
            for (String condition : conditions) {
                validateCondition(condition);
                validConditions.add(condition);
            }
        }

        String select = properties.isEmpty()
                ? "*" : WMI4JavaUtil.join(", ", properties);

        StringBuilder script = new StringBuilder(500);
        script.append(connection(namespace, computerName));
        script.append("Set wmiQueryData = objWMIService.ExecQuery(\"Select ")
                .append(select).append(" from ").append(wmiClass);
        if (!validConditions.isEmpty()) {
            script.append(" where ").append(WMI4JavaUtil.join(" AND ", validConditions));
        }
        script.append("\")").append(CRLF);
        script.append("For Each element In wmiQueryData").append(CRLF);

        int index = 0;
        for (String property : properties) {
            appendPropertyEcho(script, property, index++);
        }

        //Object separator used by WMI4Java.getWMIObjectList
        script.append("WScript.Echo \"\"").append(CRLF);
        script.append("Next").append(CRLF);
        return script.toString();
    }

    private List<String> findPropertyNames(String wmiClass, String namespace, String computerName)
            throws WMIException {
        String rawData = executeScript(
                buildListPropertiesScript(wmiClass, namespace, computerName));
        List<String> properties = new ArrayList<String>();

        if (rawData == null) {
            return properties;
        }

        for (String line : rawData.split("\\r?\\n")) {
            String property = line.trim();
            if (!property.isEmpty() && !property.startsWith("_")) {
                properties.add(property);
            }
        }
        return properties;
    }

    private static void appendPropertyEcho(StringBuilder script, String property, int index) {
        String arrayVariable = "arr" + index;
        String valueVariable = "value" + index;
        String indexVariable = "i" + index;

        script.append("If IsNull(element.").append(property).append(") Then").append(CRLF);
        script.append("WScript.Echo \"").append(property).append(": \"").append(CRLF);
        script.append("ElseIf IsArray(element.").append(property).append(") Then").append(CRLF);
        script.append(arrayVariable).append(" = element.").append(property).append(CRLF);
        script.append(valueVariable).append(" = \"\"").append(CRLF);
        script.append("For ").append(indexVariable).append(" = LBound(")
                .append(arrayVariable).append(") To UBound(").append(arrayVariable).append(")")
                .append(CRLF);
        script.append("If ").append(indexVariable).append(" > LBound(")
                .append(arrayVariable).append(") Then ").append(valueVariable).append(" = ")
                .append(valueVariable).append(" & \"|\"").append(CRLF);
        script.append("If IsNull(").append(arrayVariable).append("(")
                .append(indexVariable).append(")) Then").append(CRLF);
        script.append(valueVariable).append(" = ").append(valueVariable).append(" & \"\"")
                .append(CRLF);
        script.append("Else").append(CRLF);
        script.append(valueVariable).append(" = ").append(valueVariable).append(" & CStr(")
                .append(arrayVariable).append("(").append(indexVariable).append("))")
                .append(CRLF);
        script.append("End If").append(CRLF);
        script.append("Next").append(CRLF);
        script.append("WScript.Echo \"").append(property).append(": \" & ")
                .append(valueVariable).append(CRLF);
        script.append("Else").append(CRLF);
        script.append("WScript.Echo \"").append(property).append(": \" & element.")
                .append(property).append(CRLF);
        script.append("End If").append(CRLF);
    }

    private static String connection(String namespace, String computerName) {
        return IMPERSONATION_VARIABLE + targetComputer(computerName) + "/"
                + namespaceValue(namespace) + "\")" + CRLF;
    }

    private static String targetComputer(String computerName) {
        String target = (computerName == null || computerName.trim().isEmpty())
                ? "." : computerName.trim();
        validateConnectionPart(target, "computerName");
        return target;
    }

    private static String namespaceValue(String namespace) {
        String value = (namespace == null || "*".equals(namespace)) ? ROOT_CIMV2 : namespace;
        validateConnectionPart(value, "namespace");
        return value;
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
            throw new IllegalArgumentException("WQL condition must not be empty");
        }
        if (condition.indexOf('"') >= 0
                || condition.indexOf('\r') >= 0
                || condition.indexOf('\n') >= 0) {
            throw new IllegalArgumentException(
                    "WQL condition must not contain double quotes or line breaks: " + condition);
        }
    }
}
