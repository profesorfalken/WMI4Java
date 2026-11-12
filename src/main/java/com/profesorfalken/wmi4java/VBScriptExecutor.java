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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Default VBScript executor. It launches {@code cscript.exe}, captures both
 * standard output and standard error, enforces a timeout and checks the
 * process exit code.
 *
 * @author Javier Garcia Alonso
 */
final class VBScriptExecutor implements ScriptExecutor {

    private static final String CRLF = "\r\n";

    /**
     * Maximum time a VBScript may run before it is forcibly destroyed.
     * Override with the {@code wmi4java.commandTimeoutMillis} system property.
     */
    private static final long COMMAND_TIMEOUT_MILLIS = resolveTimeout();

    private static final long READER_JOIN_MILLIS = 2000L;

    /**
     * Charset used to decode script output. Override with the
     * {@code wmi4java.charset} system property.
     */
    private static final Charset COMMAND_CHARSET = resolveCharset();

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
                    "cmd.exe", "/C", "cscript.exe", "/NoLogo", tmpFile.getAbsolutePath());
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
            String output = collector.getOutput();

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

    private static Charset resolveCharset() {
        String charsetName = System.getProperty("wmi4java.charset");
        if (charsetName != null && !charsetName.trim().isEmpty()) {
            try {
                return Charset.forName(charsetName);
            } catch (RuntimeException ex) {
                // Fall back to the platform charset below.
            }
        }
        return Charset.defaultCharset();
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
