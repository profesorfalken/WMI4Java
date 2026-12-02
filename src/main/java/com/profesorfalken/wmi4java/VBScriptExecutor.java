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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
 * @author Javier Garcia Alonso
 */
final class VBScriptExecutor implements ScriptExecutor {

    private static final String CRLF = "\r\n";

    private static final String UNICODE_SWITCH = "//U";

    private static final String BYTE_ORDER_MARK = "\uFEFF";

    /**
     * Maximum time a VBScript may run before it is forcibly destroyed.
     * Override with the {@code wmi4java.commandTimeoutMillis} system property.
     */
    private static final long COMMAND_TIMEOUT_MILLIS = resolveTimeout();

    private static final long READER_JOIN_MILLIS = 2000L;

    private static final String CONFIGURED_CHARSET = System.getProperty("wmi4java.charset");

    private static final boolean USE_UNICODE_OUTPUT = shouldUseUnicodeOutput(CONFIGURED_CHARSET);

    /**
     * Charset used to decode script output. UTF-16LE for the default Unicode
     * mode, or the explicitly configured charset.
     */
    private static final Charset COMMAND_CHARSET = resolveOutputCharset(CONFIGURED_CHARSET);

    @Override
    public String execute(String script) throws WMIException {
        File tmpFile = null;
        Process process = null;

        try {
            tmpFile = File.createTempFile("wmi4java", ".vbs");
            try (FileWriter writer = new FileWriter(tmpFile)) {
                writer.write(script);
            }

            ProcessBuilder processBuilder = new ProcessBuilder(
                    buildCommand(tmpFile, USE_UNICODE_OUTPUT));
            processBuilder.redirectErrorStream(true);
            process = processBuilder.start();
            closeProcessInput(process);

            StreamCollector collector = new StreamCollector(process.getInputStream());
            Thread reader = new Thread(collector, "wmi4java-cscript-reader");
            reader.setDaemon(true);
            reader.start();

            if (!process.waitFor(COMMAND_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                process.waitFor();
                throw new WMIException("WMI script timed out after "
                        + COMMAND_TIMEOUT_MILLIS + " ms");
            }

            reader.join(READER_JOIN_MILLIS);

            if (reader.isAlive()) {
                throw new WMIException("Timed out while reading WMI script output");
            }

            if (collector.getReadError() != null) {
                throw new WMIException("Error reading WMI script output",
                        collector.getReadError());
            }

            int exitCode = process.exitValue();
            String output = stripByteOrderMark(collector.getOutput());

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
            if (tmpFile != null && !tmpFile.delete()) {
                tmpFile.deleteOnExit();
            }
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

    private static long resolveTimeout() {
        long timeout = Long.getLong("wmi4java.commandTimeoutMillis", 30000L);
        return timeout > 0 ? timeout : 30000L;
    }

    /**
     * Reads process output in a separate thread so that a full pipe buffer can
     * never deadlock the child process. Blank lines are preserved because the
     * WMI object-list parser uses them as object separators.
     */
    private static final class StreamCollector implements Runnable {

        private final BufferedReader reader;
        private final StringBuffer output = new StringBuffer();
        private final AtomicReference<IOException> readError = new AtomicReference<IOException>();

        private StreamCollector(InputStream inputStream) {
            this.reader = new BufferedReader(
                    new InputStreamReader(inputStream, COMMAND_CHARSET));
        }

        @Override
        public void run() {
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append(CRLF);
                }
            } catch (IOException ex) {
                readError.set(ex);
            } finally {
                try {
                    reader.close();
                } catch (IOException ex) {
                    if (readError.get() == null) {
                        readError.set(ex);
                    }
                }
            }
        }

        private String getOutput() {
            return output.toString();
        }

        private IOException getReadError() {
            return readError.get();
        }
    }
}
