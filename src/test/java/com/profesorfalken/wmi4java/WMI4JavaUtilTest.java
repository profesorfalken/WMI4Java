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
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * Tests for {@link WMI4JavaUtil}.
 *
 * @author Javier Garcia Alonso
 */
public class WMI4JavaUtilTest {

    @Test
    public void testJoinMethod() {
        List<String> paramsToJoin = Arrays.asList("one", "two", "three");

        assertEquals("one, two, three", WMI4JavaUtil.join(", ", paramsToJoin));
        assertEquals("one|two|three", WMI4JavaUtil.join("|", paramsToJoin));

        List<Integer> numbersToJoin = Arrays.asList(1, 2, 3, 18);

        assertEquals("1-2-3-18", WMI4JavaUtil.join("-", numbersToJoin));
    }

    @Test
    public void joinEmptyListReturnsEmptyString() {
        assertEquals("", WMI4JavaUtil.join(",", Collections.<String>emptyList()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void joinNullDelimiterIsRejected() {
        WMI4JavaUtil.join(null, Arrays.asList("one"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void joinNullPartsIsRejected() {
        WMI4JavaUtil.join(",", null);
    }
}
