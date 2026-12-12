package org.apache.commons.jcs4.io;

import java.io.ObjectInputFilter;

/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

/**
 * Creates an ObjectInputFilter from a system property
 */
public class JCSObjectInputFilter
{
    /** System property */
    public static final String SYSTEM_PROPERTY_SERIALIZATION_FILTER = "jcs.serialization.class.filter";

    /** The ObjectInputFilter */
    private static ObjectInputFilter objectInputFilter;

    static {
        final String filter = System.getProperty(SYSTEM_PROPERTY_SERIALIZATION_FILTER,
                "!org.codehaus.groovy.runtime.**;!org.apache.commons.collections.functors.**;!org.apache.xalan*");
        setObjectInputFilter(filter);
    }

    /**
     * @return the objectInputFilter
     */
    public static ObjectInputFilter getObjectInputFilter()
    {
        return objectInputFilter;
    }

    /**
     * Sets a new filter pattern
     *
     * @param filter the filter pattern to set
     */
    public static void setObjectInputFilter(String filter)
    {
        setObjectInputFilter(ObjectInputFilter.Config.createFilter(filter));
    }

    /**
     * Sets a new ObjectInputFilter object
     *
     * @param objectInputFilter the objectInputFilter to set
     */
    public static void setObjectInputFilter(ObjectInputFilter objectInputFilter)
    {
        JCSObjectInputFilter.objectInputFilter = objectInputFilter;
    }

    private JCSObjectInputFilter()
    {
        // no instances
    }
}