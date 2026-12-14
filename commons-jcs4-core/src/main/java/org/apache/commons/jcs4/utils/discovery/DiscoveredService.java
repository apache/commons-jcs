package org.apache.commons.jcs4.utils.discovery;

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

import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * This contains info about a discovered service. These objects are stored in a set in the
 * UDPDiscoveryService.
 */
public record DiscoveredService(
        /** Service address */
        String serviceAddress,

        /** Service port */
        int servicePort,

        /** Region names */
        List<String> cacheNames,

        /** Last time we heard from this service? */
        Instant lastHearFromTime
) implements Serializable
{
    /** For serialization. Don't change. */
    private static final long serialVersionUID = -7810164772089509751L;

    /**
     * Constructs a new instance.
     *
     * @param serviceAddress Service address
     * @param servicePort Service port
     * @param cacheNames Region names
     * @since 4.0
     */
    public DiscoveredService(final String serviceAddress, final int servicePort,
            final List<String> cacheNames)
    {
        this(serviceAddress, servicePort, cacheNames, Instant.now());
    }

    /**
     * Constructs a new instance.
     *
     * @param message incoming message
     * @since 3.1
     */
    public DiscoveredService(final UDPDiscoveryMessage message)
    {
        this(message.host(), message.port(), message.cacheNames(), Instant.now());
    }

    /**
     * NOTE - this object is often put into sets, so equals needs to be overridden.
     * <p>
     * We can't use cache names as part of the equals unless we manually only use the address and
     * port in a contains check. So that we can use normal set functionality, I've kept the cache
     * names out.
     *
     * @param otherArg other
     * @return equality based on the address/port
     */
	@Override
	public boolean equals(final Object otherArg)
	{
		if (this == otherArg)
		{
			return true;
		}
		if (otherArg instanceof DiscoveredService ds)
		{
    		return Objects.equals(serviceAddress, ds.serviceAddress) &&
    		        servicePort == ds.servicePort;
		}

		return false;
    }

    /** @return hash code based on address/port */
	@Override
	public int hashCode()
	{
		return Objects.hash(serviceAddress, servicePort);
	}

    /**
     * @return string for debugging purposes.
     */
    @Override
    public String toString()
    {
        final StringBuilder buf = new StringBuilder();
        buf.append( "\n DiscoveredService" );
        buf.append( "\n CacheNames = [" + cacheNames() + "]" );
        buf.append( "\n ServiceAddress = [" + serviceAddress() + "]" );
        buf.append( "\n ServicePort = [" + servicePort() + "]" );
        buf.append( "\n LastHearFromTime = [" + lastHearFromTime() + "]" );
        return buf.toString();
    }
}
