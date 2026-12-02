![](https://img.shields.io/maven-central/v/com.profesorfalken/WMI4Java.svg)
[![CI](https://github.com/profesorfalken/WMI4Java/actions/workflows/build.yml/badge.svg?branch=master)](https://github.com/profesorfalken/WMI4Java/actions/workflows/build.yml)
[![Javadoc](https://javadoc.io/badge2/com.profesorfalken/WMI4Java/javadoc.svg)](https://javadoc.io/doc/com.profesorfalken/WMI4Java)
![](https://img.shields.io/badge/Java-8%2B-orange)
![](https://img.shields.io/github/license/profesorfalken/WMI4Java.svg)

# WMI4Java
Java API to perform WMI queries.

## Requirements

* Java 8 or newer at runtime.
* Windows (WMI is a Windows technology).
* Windows PowerShell for the default engine, or `cscript.exe` for the
  VBScript engine.

## Installation

Add the dependency to your project:

```xml
<dependency>
    <groupId>com.profesorfalken</groupId>
    <artifactId>WMI4Java</artifactId>
    <version>1.7.1</version>
</dependency>
```

Or download the JAR from
[Maven Central](https://repo1.maven.org/maven2/com/profesorfalken/WMI4Java/1.7.1/WMI4Java-1.7.1.jar).
The library depends on
[jPowerShell](https://github.com/profesorfalken/jPowerShell) for the default
engine.

## What's new in 1.7.1

* VBScript output now uses `cscript //U` and UTF-16LE by default, preserving
  non-ASCII characters regardless of the Windows code page.
* `wmi4java.charset` remains available as an explicit legacy encoding mode.
* PowerShell object output uses `Out-String -Width 8192`, preventing long
  values from being wrapped or truncated by `Format-List`.
* Includes the README updates for WinRM scope and project badges.

## Basic Usage

### List all WMI class names from root/cimv2 (default namespace)

```java
List<String> wmiClassesList = WMI4Java.get().listClasses();
```

### List all WMI class names from root/WMI

```java
List<String> wmiClassesList = WMI4Java.get().namespace("root/WMI").listClasses();
```

### Get all the properties of a WMI object

```java
// Example: Win32_BIOS
Map<String, String> wmiObjectProperties = WMI4Java.get().getWMIObject("Win32_BIOS");
```

### Get a list of WMI objects

Use `getWMIObjectList` when a class can return more than one object
(processes, printers, network adapters, etc.):

```java
List<Map<String, String>> printers = WMI4Java.get()
        .getWMIObjectList("Win32_PRINTER");
```

`getWMIObject` returns a single flat map and is only appropriate for classes
that return one object.

### Get raw output as a string

```java
String raw = WMI4Java.get().getRawWMIObjectOutput("Win32_BIOS");
```

### Filter results by property value

The filter syntax depends on the engine:

* PowerShell engine: PowerShell `Where-Object` script block.
* VBScript engine: WQL `WHERE` condition.

```java
// PowerShell engine
String processes = WMI4Java.get()
        .filters(Arrays.asList("$_.Name -eq \"java.exe\""))
        .getRawWMIObjectOutput("Win32_Process");

// VBScript engine
String processesVBS = WMI4Java.get().VBSEngine()
        .filters(Arrays.asList("Name = 'java.exe'"))
        .getRawWMIObjectOutput("Win32_Process");
```

### Get only specific properties

```java
String raw = WMI4Java.get()
        .properties(Arrays.asList("Name", "CommandLine", "ProcessId"))
        .getRawWMIObjectOutput("Win32_Process");
```

## Engines

WMI4Java supports two interchangeable engines:

* **PowerShell** (default). It uses jPowerShell and Windows PowerShell
  (`Get-WMIObject`). If only PowerShell 7 is installed, use the VBScript
  engine instead.
* **VBScript**. It creates a temporary `.vbs` file and runs it with
  `cscript.exe`. This engine is useful when PowerShell is unavailable or
  restricted.

Select the VBScript engine explicitly:

```java
WMI4Java.get().VBSEngine().getWMIObject("Win32_BIOS");
```

## Remote WMI and WinRM

Remote access is performed through WMI over DCOM: `computerName(...)` is passed
to `Get-WmiObject -ComputerName` in the PowerShell engine or to the
`winmgmts:!\\host/root/cimv2` moniker in VBScript. WinRM/WSMan is **out of
scope** for WMI4Java; use `Invoke-Command` or a `Get-CimInstance` session over
WSMan if you need WinRM.

## Error Handling

All query methods throw `WMIException`, an unchecked exception. Scripts are
checked for a non-zero exit code, and a timeout aborts a script that does not
finish in time:

* `wmi4java.commandTimeoutMillis` (VBScript, default `30000`)
* `wmi4java.powershellTimeoutMillis` (PowerShell, default `20000`)

By default the VBScript engine runs `cscript` with `//U` and decodes the output
as UTF-16LE. If you need the legacy non-Unicode mode, set
`wmi4java.charset` to the Windows code page (for example
`-Dwmi4java.charset=windows-1251`); in that case `//U` is not used. The values
`UTF-16` and `UTF-16LE` keep Unicode mode enabled. The VBScript engine handles
`null` and array-valued properties, joining array elements with `|`.

Instances are mutable and are not thread-safe. Create one instance per thread
or synchronize access when reusing a fluent configuration.

## License

Apache License, Version 2.0. See [LICENSE](LICENSE).
