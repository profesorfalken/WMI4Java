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

/**
 * Executes a generated VBScript and returns its output.
 *
 * <p>This abstraction exists so that the VBScript engine can be tested without
 * launching {@code cscript.exe}.</p>
 *
 * @author Javier Garcia Alonso
 */
interface ScriptExecutor {

    /**
     * Executes the supplied VBScript.
     *
     * @param script VBScript source
     * @return script output
     * @throws WMIException if the script cannot be executed or finishes in error
     */
    String execute(String script) throws WMIException;
}
