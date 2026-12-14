package org.apache.commons.jcs4.utils.discovery;

import java.io.IOException;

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
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
 * The message sent by the discovery mechanism.
 */
public record UDPDiscoveryMessage(
        /** The message type */
        UDPDiscoveryBroadcastType messageType,

        /** UDP host */
        String host,

        /** Udp port */
        int port,

        /** Id of the requester, allows self-filtration */
        long requesterId,

        /** Names of regions */
        List<String> cacheNames
) implements Serializable
{
    /** Don't change */
    private static final long serialVersionUID = -5332377899560951793L;

    /**
     * Read one message from a ByteBuffer
     *
     * @param in the input ByteBuffer
     * @return the message object
     * @throws IOException if the message could not be read
     */
    public static UDPDiscoveryMessage read(ByteBuffer in) throws IOException
    {
        byte broadcastType = in.get();
        UDPDiscoveryBroadcastType messageType = switch (broadcastType) {
            case 1 -> UDPDiscoveryBroadcastType.PASSIVE;
            case 2 -> UDPDiscoveryBroadcastType.REMOVE;
            case 3 -> UDPDiscoveryBroadcastType.REQUEST;
            default ->
                throw new IOException("Unexpected broadcast type: " + broadcastType);
        };

        String host = null;
        short hostLength = in.getShort();
        if (hostLength < 0 || hostLength > 253)
        {
            throw new IOException("Invalid hostname length " + hostLength);
        }
        if (hostLength > 0)
        {
            byte[] hostBytes = new byte[hostLength];
            in.get(hostBytes, 0, hostLength);
            host = new String(hostBytes, StandardCharsets.UTF_8);
        }
        int port = in.getInt();
        if (port <= 0 || port > 65535)
        {
            throw new IOException("Invalid port number " + port);
        }
        long requesterId = in.getLong();
        byte cacheCount = in.get();
        if (cacheCount < 0)
        {
            throw new IOException("Invalid size of cacheName list " + cacheCount);
        }
        ArrayList<String> cacheNames = new ArrayList<>(cacheCount);
        for (int i = 0; i < cacheCount; i++)
        {
            short cacheNameLength = in.getShort();
            if (cacheNameLength > 0)
            {
                byte[] cacheNameBytes = new byte[cacheNameLength];
                in.get(cacheNameBytes, 0, cacheNameLength);
                String cacheName = new String(cacheNameBytes, StandardCharsets.UTF_8);
                cacheNames.add(cacheName);
            }
        }

        return new UDPDiscoveryMessage(messageType, host, port, requesterId, cacheNames);
    }

    /**
     * Write this message to the ByteBuffer
     *
     * @param out the target ByteBuffer
     * @throws IOException if the message could not be written
     */
    public void write(ByteBuffer out) throws IOException
    {
        byte broadcastType = switch (messageType()) {
            case PASSIVE -> 1;
            case REMOVE -> 2;
            case REQUEST -> 3;
        };
        out.put(broadcastType);

        if (host() == null)
        {
            out.putShort((short) 0);
        }
        else if (host().length() > 253)
        {
            throw new IOException("Invalid hostname length " + host().length());
        }
        else
        {
            byte[] hostBytes = host().getBytes(StandardCharsets.UTF_8);
            out.putShort((short) hostBytes.length);
            out.put(hostBytes, 0, hostBytes.length);
        }

        if (port() <= 0 || port() > 65535)
        {
            throw new IOException("Invalid port number " + port());
        }
        out.putInt(port());
        out.putLong(requesterId());
        if (cacheNames() == null)
        {
            out.put((byte) 0);
        }
        else
        {
            byte count = (byte) cacheNames().size();
            out.put(count);
            for (final String cacheName : cacheNames())
            {
                if (cacheName == null)
                {
                    out.putShort((short) 0);
                }
                else
                {
                    byte[] cacheNameBytes = cacheName.getBytes(StandardCharsets.UTF_8);
                    out.putShort((short) cacheNameBytes.length);
                    out.put(cacheNameBytes, 0, cacheNameBytes.length);
                }
                if (--count == 0)
                {
                    break;
                }
            }
        }

        out.flip();
    }

    /**
     * @return debugging string
     */
    @Override
    public String toString()
    {
        final StringBuilder buf = new StringBuilder();
        buf.append( "\n host = [" + host + "]" );
        buf.append( "\n port = [" + port + "]" );
        buf.append( "\n requesterId = [" + requesterId + "]" );
        buf.append( "\n messageType = [" + messageType + "]" );
        buf.append( "\n Cache Names" );
        for (final String name : cacheNames)
        {
            buf.append( " cacheName = [" + name + "]" );
        }
        return buf.toString();
    }
}
