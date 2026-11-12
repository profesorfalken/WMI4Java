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
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class that allows to get WMI information. <br>
 * It should be instantiated using a static method and can be easily configured
 * using chained methods.
 * <p>
 * Example:
 * <code>WMI4Java.get().computerName(".").namespace("root/cimv2").getWMIObject("Win32_BaseBoard");</code>
 * <p>
 * The default computer name is {@code .} and the default namespace is
 * {@code root/cimv2}.
 * <p>
 * All methods throw the unchecked {@link WMIException}, so it can be handled
 * optionally.
 * <p>
 * It supports two engines:
 * <ul>
 * <li>PowerShell, through the jPowerShell project</li>
 * <li>VBScript, through {@code cscript.exe}</li>
 * </ul>
 *
 * Instances are mutable and are not thread-safe. Create one instance per
 * thread or synchronize access when reusing the fluent configuration.
 *
 * @see <a href="https://github.com/profesorfalken/jPowerShell">jPowerShell</a>
 * @author Javier Garcia Alonso
 */
public class WMI4Java {

    private static final String NEWLINE_REGEX = "\\r?\\n";
    private static final String OBJECT_SEPARATOR_REGEX = "\\r?\\n\\s*\\r?\\n";

    private String namespace = "*";
    private String computerName = ".";
    private boolean forceVBEngine = false;

    private final WMIStub stub;

    private List<String> properties = null;
    private List<String> filters = null;

    // Private constructor. Instances must be created with get().
    private WMI4Java() {
        this(null);
    }

    // Visible for tests so that a fake stub can be injected.
    WMI4Java(WMIStub stub) {
        this.stub = stub;
    }

    private WMIStub getWMIStub() {
        if (stub != null) {
            return stub;
        }
        if (this.forceVBEngine) {
            return new WMIVBScript();
        }
        return new WMIPowerShell();
    }

    /**
     * Static creation of instance.
     *
     * @return a new WMI4Java instance
     */
    public static WMI4Java get() {
        return new WMI4Java();
    }

    /**
     * Sets a specific namespace. The default namespace is {@code root/cimv2}.
     *
     * @param namespace namespace to use, for example {@code root/WMI}
     * @return this instance, for call chaining
     * @throws IllegalArgumentException if the namespace is empty or contains
     * invalid characters
     */
    public WMI4Java namespace(String namespace) {
        if (namespace == null || namespace.trim().isEmpty()) {
            throw new IllegalArgumentException("namespace must not be empty");
        }
        String value = namespace.trim();
        validateConnectionPart(value, "namespace");
        this.namespace = value;
        return this;
    }

    /**
     * Sets a specific computer name. The default computer name is {@code .}.
     *
     * @param computerName target computer; empty means the local computer
     * @return this instance, for call chaining
     * @throws IllegalArgumentException if the name contains invalid characters
     */
    public WMI4Java computerName(String computerName) {
        if (computerName == null) {
            throw new IllegalArgumentException("computerName must not be null");
        }
        String value = computerName.trim();
        if (value.isEmpty()) {
            value = ".";
        }
        validateConnectionPart(value, "computerName");
        this.computerName = value;
        return this;
    }

    /**
     * Forces the use of the PowerShell engine.
     *
     * @return this instance, for call chaining
     */
    public WMI4Java PowerShellEngine() {
        this.forceVBEngine = false;
        return this;
    }

    /**
     * Forces the use of the VBScript engine.
     *
     * @return this instance, for call chaining
     */
    public WMI4Java VBSEngine() {
        this.forceVBEngine = true;
        return this;
    }

    /**
     * Sets the list of required object properties.
     *
     * @param properties list with the names of the properties to extract, or
     * {@code null} to retrieve all of them
     * @return this instance, for call chaining
     * @throws IllegalArgumentException if the list contains a null or empty
     * property name
     */
    public WMI4Java properties(List<String> properties) {
        if (properties == null) {
            this.properties = null;
            return this;
        }
        List<String> copy = new ArrayList<String>(properties.size());
        for (String property : properties) {
            if (property == null || property.trim().isEmpty()) {
                throw new IllegalArgumentException("property names must not be empty");
            }
            copy.add(property.trim());
        }
        this.properties = copy;
        return this;
    }

    /**
     * Sets the list of filters used when performing the WMI query.
     *
     * @param filters filters to apply, or {@code null} for no filtering
     * @return this instance, for call chaining
     * @throws IllegalArgumentException if the list contains a null or empty
     * filter
     */
    public WMI4Java filters(List<String> filters) {
        if (filters == null) {
            this.filters = null;
            return this;
        }
        List<String> copy = new ArrayList<String>(filters.size());
        for (String filter : filters) {
            if (filter == null || filter.trim().isEmpty()) {
                throw new IllegalArgumentException("filters must not be empty");
            }
            copy.add(filter.trim());
        }
        this.filters = copy;
        return this;
    }

    /**
     * Queries and lists the WMI classes.
     *
     * @return a sorted list with the names of the existing classes
     * @throws WMIException if the query fails
     */
    public List<String> listClasses() throws WMIException {
        List<String> wmiClasses = new ArrayList<String>();

        try {
            String rawData = getWMIStub().listClasses(this.namespace, this.computerName);

            if (rawData != null) {
                for (String line : rawData.split(NEWLINE_REGEX)) {
                    String className = line.trim();
                    if (!className.isEmpty() && !className.startsWith("_")) {
                        wmiClasses.add(className);
                    }
                }
            }

            // Remove duplicates and sort the result
            Set<String> uniqueClasses = new LinkedHashSet<String>(wmiClasses);
            wmiClasses.clear();
            wmiClasses.addAll(uniqueClasses);
            Collections.sort(wmiClasses);
        } catch (WMIException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new WMIException("Error calling WMI4Java", ex);
        }

        return wmiClasses;
    }

    /**
     * Queries a WMI class and returns all the available properties.
     *
     * @param wmiClass the WMI class to query
     * @return a list with the names of the existing properties in the class
     * @throws WMIException if the query fails
     */
    public List<String> listProperties(String wmiClass) throws WMIException {
        List<String> foundPropertiesList = new ArrayList<String>();

        try {
            String rawData = getWMIStub().listProperties(
                    wmiClass, this.namespace, this.computerName);

            if (rawData != null) {
                for (String line : rawData.split(NEWLINE_REGEX)) {
                    String property = line.trim();
                    if (!property.isEmpty() && !property.startsWith("_")) {
                        foundPropertiesList.add(property);
                    }
                }
            }

            List<String> notAllowed = Arrays.asList(
                    "Equals", "GetHashCode", "GetType", "ToString");
            foundPropertiesList.removeAll(notAllowed);
        } catch (WMIException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new WMIException("Error calling WMI4Java", ex);
        }

        return foundPropertiesList;
    }

    /**
     * Queries all the object data for a specific class.
     * <p>
     * <b>WARNING</b> This method returns a flat object. If you need to
     * retrieve a list of objects, use {@link #getWMIObjectList(WMIClass)}
     * instead.
     *
     * @param wmiClass enum that contains the most used classes (root/cimv2)
     * @return map with the key and the value of all the properties
     * @throws WMIException if the query fails
     */
    public Map<String, String> getWMIObject(WMIClass wmiClass) {
        return getWMIObject(wmiClass.getName());
    }

    /**
     * Queries all the object data for a specific class.
     * <p>
     * <b>WARNING</b> This method returns a flat object. If you need to
     * retrieve a list of objects, use {@link #getWMIObjectList(String)}
     * instead.
     *
     * @param wmiClass the WMI class to query
     * @return map with the key and the value of all the properties
     * @throws WMIException if the query fails
     */
    public Map<String, String> getWMIObject(String wmiClass) throws WMIException {
        Map<String, String> foundProperties = new LinkedHashMap<String, String>();
        String rawData = getRawWMIObjectOutput(wmiClass);
        parseProperties(rawData, foundProperties);
        return foundProperties;
    }

    /**
     * Queries a list of object data for a specific class.
     * <p>
     * This method should be used to retrieve a list of objects instead of a
     * flat key/value object.
     *
     * @param wmiClass enum that contains the most used classes (root/cimv2)
     * @return list of key/value elements, one per found object
     * @throws WMIException if the query fails
     */
    public List<Map<String, String>> getWMIObjectList(WMIClass wmiClass) {
        return getWMIObjectList(wmiClass.getName());
    }

    /**
     * Queries a list of object data for a specific class.
     * <p>
     * This method should be used to retrieve a list of objects instead of a
     * flat key/value object.
     *
     * @param wmiClass the WMI class to query
     * @return list of key/value elements, one per found object
     * @throws WMIException if the query fails
     */
    public List<Map<String, String>> getWMIObjectList(String wmiClass) throws WMIException {
        List<Map<String, String>> foundObjects = new ArrayList<Map<String, String>>();
        String rawData = getRawWMIObjectOutput(wmiClass);

        if (rawData == null || rawData.trim().isEmpty()) {
            return foundObjects;
        }

        String[] dataStringObjects = rawData.trim().split(OBJECT_SEPARATOR_REGEX);
        for (String dataStringObject : dataStringObjects) {
            Map<String, String> objectProperties = new LinkedHashMap<String, String>();
            parseProperties(dataStringObject, objectProperties);
            if (!objectProperties.isEmpty()) {
                foundObjects.add(objectProperties);
            }
        }

        return foundObjects;
    }

    /**
     * Queries all the raw object data for a specific class.
     *
     * @param wmiClass enum that contains the most used classes (root/cimv2)
     * @return string with all the properties of the object
     * @throws WMIException if the query fails
     */
    public String getRawWMIObjectOutput(WMIClass wmiClass) {
        return getRawWMIObjectOutput(wmiClass.getName());
    }

    /**
     * Queries all the raw object data for a specific class.
     *
     * @param wmiClass the name of the class to query
     * @return string with all the properties of the object
     * @throws WMIException if the query fails
     */
    public String getRawWMIObjectOutput(String wmiClass) throws WMIException {
        try {
            String rawData;
            if (this.properties != null || this.filters != null) {
                rawData = getWMIStub().queryObject(
                        wmiClass, this.properties, this.filters,
                        this.namespace, this.computerName);
            } else {
                rawData = getWMIStub().listObject(
                        wmiClass, this.namespace, this.computerName);
            }
            return rawData == null ? "" : rawData;
        } catch (WMIException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new WMIException("Error calling WMI4Java", ex);
        }
    }

    private static void parseProperties(String rawData, Map<String, String> target) {
        if (rawData == null) {
            return;
        }

        for (String line : rawData.split(NEWLINE_REGEX)) {
            int separator = line.indexOf(':');
            if (separator < 0) {
                continue;
            }

            String key = line.substring(0, separator).trim();
            if (key.isEmpty()) {
                continue;
            }

            String value = line.substring(separator + 1).trim();
            target.put(key, value);
        }
    }

    private static void validateConnectionPart(String value, String description) {
        if (value.indexOf('"') >= 0
                || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException(
                    description + " contains invalid characters: " + value);
        }
    }
}
