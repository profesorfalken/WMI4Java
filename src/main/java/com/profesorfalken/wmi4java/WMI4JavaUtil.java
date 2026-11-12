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
 * Utility methods for WMI4Java.
 *
 * @author Javier Garcia Alonso
 */
public final class WMI4JavaUtil {

    private WMI4JavaUtil() {
    }

    /**
     * Joins the elements of an iterable with the supplied delimiter.
     *
     * @param delimiter delimiter placed between elements; must not be null
     * @param parts elements to join; must not be null
     * @return the joined string, or an empty string if there are no elements
     * @throws IllegalArgumentException if the delimiter or the iterable is null
     */
    public static String join(String delimiter, Iterable<?> parts) {
        if (delimiter == null) {
            throw new IllegalArgumentException("delimiter must not be null");
        }
        if (parts == null) {
            throw new IllegalArgumentException("parts must not be null");
        }

        StringBuilder joinedString = new StringBuilder();
        boolean first = true;

        for (final Object part : parts) {
            if (!first) {
                joinedString.append(delimiter);
            }
            joinedString.append(part);
            first = false;
        }

        return joinedString.toString();
    }
}
