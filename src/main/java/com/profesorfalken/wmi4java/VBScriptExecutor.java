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

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Default VBScript executor. It launches {@code cscript.exe}, captures both
 * standard output and standard error, enforces a timeout and checks the
 * process exit code.
 *
 * <p>By default the script is executed with {@code //U} and its output is
 * decoded as UTF-16LE, which preserves non-ASCII characters independently of
 * the Windows code page. Set {@code -Dwmi4java.charset=...} to use the legacy
 * non-Unicode output mode with an explicit charset.</p>
 *
 * <p>Output is redirected to a temporary file because {@code cscript //U} only
 * emits Unicode when its output is redirected, not when it is connected to a
 * pipe.</p>
 *
 * @author Javier Garcia Alonso
 */
final class VBScriptExecutor implements ScriptExecutor {

    private static final String UNICODE_SWITCH = "//U";

    private static final String BYTE_ORDER_MARK = "\uFEFF";

    /**
     * Maximum time a VBScript may run before it is forcibly destroyed.
     * Override with the {@code wmi4java.commandTimeoutMillis} system property.
     */
    private static final long COMMAND_TIMEOUT_MILLIS = resolveTimeout();

    private static final String CONFIGURED_CHARSET = System.getProperty("wmi4java.charset");

    private static final boolean USE_UNICODE_OUTPUT = shouldUseUnicodeOutput(CONFIGURED_CHARSET);

    /**
     * Charset used to decode script output. UTF-16LE for the default Unicode
     * mode, or the explicitly configured charset.
     */
    private static final Charset COMMAND_CHARSET = resolveOutputCharset(CONFIGURED_CHARSET);

    @Override
    public String execute(String script) throws WMIException {
        File scriptFile = null;
        File outputFile = null;
        Process process = null;

        try {
            scriptFile = File.createTempFile("wmi4java", ".vbs");
            try (FileWriter writer = new FileWriter(scriptFile)) {
                writer.write(script);
            }

            outputFile = File.createTempFile("wmi4java", ".out");

            ProcessBuilder processBuilder = new ProcessBuilder(
                    buildCommand(scriptFile, USE_UNICODE_OUTPUT));
            processBuilder.redirectErrorStream(true);
            processBuilder.redirectOutput(outputFile);
            process = processBuilder.start();
            closeProcessInput(process);

            if (!process.waitFor(COMMAND_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                process.waitFor();
                throw new WMIException("WMI script timed out after "
                        + COMMAND_TIMEOUT_MILLIS + " ms");
            }

            int exitCode = process.exitValue();
            String output = stripByteOrderMark(new String(
                    Files.readAllBytes(outputFile.toPath()), COMMAND_CHARSET));

            if (exitCode != 0) {
                throw new WMIException("WMI script failed with exit code " + exitCode
                        + (output.isEmpty() ? "" : ": " + output));
            }

            return output.trim();
        } catch (IOException ex) {
            throw new WMIException("Error executing WMI script", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
            }
            throw new WMIException("Interrupted while executing WMI script", ex);
        } finally {
            deleteQuietly(scriptFile);
            deleteQuietly(outputFile);
        }
    }

    /**
     * Builds the command used to execute a VBScript.
     *
     * @param scriptFile script to execute
     * @param unicodeOutput whether {@code cscript //U} must be used
     * @return command and arguments
     */
    static List<String> buildCommand(File scriptFile, boolean unicodeOutput) {
        List<String> command = new ArrayList<String>();
        command.add("cmd.exe");
        command.add("/C");
        command.add("cscript.exe");
        if (unicodeOutput) {
            command.add(UNICODE_SWITCH);
        }
        command.add("/NoLogo");
        command.add(scriptFile.getAbsolutePath());
        return command;
    }

    /**
     * Decides whether Unicode output is used for the configured charset.
     * No charset, {@code UTF-16} and {@code UTF-16LE} select Unicode output;
     * any other charset explicitly selects the legacy mode.
     *
     * @param charsetName configured charset, or {@code null}
     * @return {@code true} when {@code cscript //U} should be used
     */
    static boolean shouldUseUnicodeOutput(String charsetName) {
        if (charsetName == null || charsetName.trim().isEmpty()) {
            return true;
        }
        String value = charsetName.trim();
        return "UTF-16".equalsIgnoreCase(value) || "UTF-16LE".equalsIgnoreCase(value);
    }

    /**
     * Resolves the charset used to decode script output.
     *
     * @param charsetName configured charset, or {@code null}
     * @return UTF-16LE for Unicode mode, otherwise the configured/default charset
     */
    static Charset resolveOutputCharset(String charsetName) {
        if (shouldUseUnicodeOutput(charsetName)) {
            return StandardCharsets.UTF_16LE;
        }
        try {
            return Charset.forName(charsetName.trim());
        } catch (RuntimeException ex) {
            return Charset.defaultCharset();
        }
    }

    /**
     * Removes a leading byte-order mark, which {@code cscript //U} may emit.
     *
     * @param output raw script output
     * @return output without a leading BOM
     */
    static String stripByteOrderMark(String output) {
        if (output != null && output.startsWith(BYTE_ORDER_MARK)) {
            return output.substring(BYTE_ORDER_MARK.length());
        }
        return output;
    }

    private static void closeProcessInput(Process process) {
        try {
            process.getOutputStream().close();
        } catch (IOException ex) {
            // The script does not read stdin; closing it is only a safety measure.
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null && !file.delete()) {
            file.deleteOnExit();
        }
    }

    private static long resolveTimeout() {
        long timeout = Long.getLong("wmi4java.commandTimeoutMillis", 30000L);
        return timeout > 0 ? timeout : 30000L;
    }
}
