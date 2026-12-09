package org.apache.commons.jcs4.auxiliary.disk;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.commons.jcs4.TestLogConfigurationUtil;
import org.apache.commons.jcs4.auxiliary.disk.behavior.IDiskCacheAttributes;
import org.apache.commons.jcs4.auxiliary.disk.indexed.IndexedDiskCacheAttributes;
import org.apache.commons.jcs4.engine.CacheElement;
import org.apache.commons.jcs4.engine.CacheStatus;
import org.apache.commons.jcs4.engine.ElementAttributes;
import org.apache.commons.jcs4.engine.behavior.ICacheElement;
import org.apache.commons.jcs4.engine.behavior.ICacheEventQueue.QueueType;
import org.apache.commons.jcs4.engine.behavior.IElementAttributes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Tests for the abstract disk cache. It's largely tested by actual instances. */
class AbstractDiskCacheUnitTest
{
    /** Concrete, testable instance. */
    protected static class AbstractDiskCacheTestInstance<K, V>
        extends AbstractDiskCache<K, V>
    {
        /** Internal map */
        protected Map<K, ICacheElement<K, V>> map = new HashMap<>();

        /** Used by the abstract aux class */
        protected IDiskCacheAttributes diskCacheAttributes;

        /**
         * Creates the disk cache.
         *
         * @param attr
         */
        public AbstractDiskCacheTestInstance( final IDiskCacheAttributes attr )
        {
            super( attr );
            diskCacheAttributes = attr;
            setAlive(true);
        }

        /**
         * The location on disk
         *
         * @return "memory"
         */
        @Override
        protected String getEventLoggingExtraInfo()
        {
            return "memory";
        }

        /**
         * Return the keys in this cache.
         *
         * @see org.apache.commons.jcs4.auxiliary.disk.AbstractDiskCache#getKeySet()
         */
        @Override
        public Set<K> getKeySet() throws IOException
        {
            return new HashSet<>(map.keySet());
        }

        /**
         * @return map.size()
         */
        @Override
        public int getSize()
        {
            return map.size();
        }

        /**
         * @throws IOException
         */
        @Override
        protected void processDispose()
            throws IOException
        {
            //System.out.println( "processDispose" );
        }

        /**
         * @param key
         * @return ICacheElement
         * @throws IOException
         */
        @Override
        protected ICacheElement<K, V> processGet( final K key )
            throws IOException
        {
            //System.out.println( "processGet: " + key );
            return map.get( key );
        }

        /**
         * @param pattern
         * @return Collections.EMPTY_MAP
         * @throws IOException
         */
        @Override
        protected Map<K, ICacheElement<K, V>> processGetMatching( final String pattern )
            throws IOException
        {
            return Collections.emptyMap();
        }

        /**
         * @param key
         * @return false
         * @throws IOException
         */
        @Override
        protected boolean processRemove( final K key )
            throws IOException
        {
            return map.remove( key ) != null;
        }

        /**
         * @throws IOException
         */
        @Override
        protected void processRemoveAll()
            throws IOException
        {
            //System.out.println( "processRemoveAll" );
            map.clear();
        }

        /**
         * @param cacheElement
         * @throws IOException
         */
        @Override
        protected void processUpdate( final ICacheElement<K, V> cacheElement )
            throws IOException
        {
            //System.out.println( "processUpdate: " + cacheElement );
            map.put( cacheElement.key(), cacheElement );
        }
    }

    /**
     * Disk cache that pauses an old write while a replacement is queued.
     */
    private static class BlockingDiskCache extends AbstractDiskCacheTestInstance<String, String>
    {
        private final CountDownLatch updateStarted = new CountDownLatch(1);
        private final CountDownLatch releaseUpdate = new CountDownLatch(1);
        private final CountDownLatch barrierReached = new CountDownLatch(1);

        /**
         * Constructs a cache with a single writer for predictable event ordering.
         *
         * @param attributes the disk cache attributes
         */
        BlockingDiskCache(final IndexedDiskCacheAttributes attributes)
        {
            super(attributes);
        }

        @Override
        protected void processUpdate(final ICacheElement<String, String> element) throws IOException
        {
            if ("old".equals(element.value()))
            {
                updateStarted.countDown();
                try
                {
                    if (!releaseUpdate.await(10, TimeUnit.SECONDS))
                    {
                        throw new IOException("Timed out waiting to release the old write");
                    }
                }
                catch (final InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                    throw new IOException(e);
                }
            }
            super.processUpdate(element);
            if ("barrier".equals(element.key()))
            {
                barrierReached.countDown();
            }
        }
    }

    /**
     * Creates a cache whose first write can be held while another operation runs.
     *
     * @param cacheName the unique cache name
     * @param maxPurgatorySize the write buffer size, or -1 for an unbounded buffer
     * @return the cache
     */
    private static BlockingDiskCache newBlockingDiskCache(final String cacheName, final int maxPurgatorySize)
    {
        final IndexedDiskCacheAttributes attributes = new IndexedDiskCacheAttributes();
        attributes.setCacheName(cacheName);
        attributes.setEventQueueType(QueueType.SINGLE);
        attributes.setMaxPurgatorySize(maxPurgatorySize);
        return new BlockingDiskCache(attributes);
    }

    /**
     * Verify that alive is set to false..
     *
     * @throws IOException
     */
    @Test
    void testDispose()
        throws IOException
    {
        // SETUP
        final String cacheName = "testDispose";
        final IDiskCacheAttributes diskCacheAttributes = new IndexedDiskCacheAttributes();
        diskCacheAttributes.setCacheName( cacheName );

        final AbstractDiskCacheTestInstance<String, String> diskCache = new AbstractDiskCacheTestInstance<>( diskCacheAttributes );

        final String key = "myKey";
        final String value = "myValue";
        final IElementAttributes elementAttributes = new ElementAttributes();
        final ICacheElement<String, String> cacheElement = new CacheElement<>( cacheName, key, value, elementAttributes );

        diskCache.update( cacheElement );

        // DO WORK
        diskCache.dispose();

        // VERIFY
        assertFalse( diskCache.isAlive(), "disk cache should not be alive." );
        assertEquals( CacheStatus.DISPOSED, diskCache.getStatus(), "Status should be disposed" );
    }

    /**
     * Verifies that completing an old write does not discard its queued replacement.
     */
    @ParameterizedTest
    @ValueSource(ints = {-1, 5000})
    void testPendingUpdateRetainsReplacement(final int maxPurgatorySize) throws Exception
    {
        final String cacheName = "testPendingUpdateRetainsReplacement" + maxPurgatorySize;
        final BlockingDiskCache diskCache = newBlockingDiskCache(cacheName, maxPurgatorySize);
        try
        {
            diskCache.update(new CacheElement<>(cacheName, "key", "old"));
            assertTrue(diskCache.updateStarted.await(10, TimeUnit.SECONDS));
            diskCache.update(new CacheElement<>(cacheName, "key", "new"));
            diskCache.releaseUpdate.countDown();
            diskCache.update(new CacheElement<>(cacheName, "barrier", "barrier"));
            assertTrue(diskCache.barrierReached.await(10, TimeUnit.SECONDS));
            assertEquals("new", diskCache.get("key").value());
            assertEquals("new", diskCache.map.get("key").value());
        }
        finally
        {
            diskCache.releaseUpdate.countDown();
            diskCache.dispose();
        }
    }

    /**
     * Verifies that removal waits for an old write even after its queued entry is replaced.
     */
    @ParameterizedTest
    @ValueSource(ints = {-1, 5000})
    void testRemoveWaitsForReplacedPendingUpdate(final int maxPurgatorySize) throws Exception
    {
        final String cacheName = "testRemoveWaitsForReplacedPendingUpdate" + maxPurgatorySize;
        final BlockingDiskCache diskCache = newBlockingDiskCache(cacheName, maxPurgatorySize);
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        try
        {
            diskCache.update(new CacheElement<>(cacheName, "key", "old"));
            assertTrue(diskCache.updateStarted.await(10, TimeUnit.SECONDS));
            diskCache.update(new CacheElement<>(cacheName, "key", "new"));
            final CountDownLatch removalStarted = new CountDownLatch(1);
            final Future<Boolean> removal = executor.submit(() -> {
                removalStarted.countDown();
                return diskCache.remove("key");
            });
            assertTrue(removalStarted.await(10, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> removal.get(100, TimeUnit.MILLISECONDS),
                    "Removal must wait for the old write to finish");
            diskCache.releaseUpdate.countDown();
            removal.get(10, TimeUnit.SECONDS);
            diskCache.update(new CacheElement<>(cacheName, "barrier", "barrier"));
            assertTrue(diskCache.barrierReached.await(10, TimeUnit.SECONDS));
            assertNull(diskCache.get("key"));
            assertNull(diskCache.map.get("key"));
        }
        finally
        {
            diskCache.releaseUpdate.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            diskCache.dispose();
        }
    }

    /**
     * Verify that removeAll is allowed.
     *
     * @throws IOException
     */
    @Test
    void testRemoveAll_allowed()
        throws IOException
    {
        // SETUP
        final IndexedDiskCacheAttributes diskCacheAttributes = new IndexedDiskCacheAttributes();
        diskCacheAttributes.setAllowRemoveAll( true );

        final AbstractDiskCacheTestInstance<String, String> diskCache = new AbstractDiskCacheTestInstance<>( diskCacheAttributes );

        final String cacheName = "testRemoveAll_allowed";
        final String key = "myKey";
        final String value = "myValue";
        final IElementAttributes elementAttributes = new ElementAttributes();
        final ICacheElement<String, String> cacheElement = new CacheElement<>( cacheName, key, value, elementAttributes );

        diskCache.update( cacheElement );

        // DO WORK
        diskCache.removeAll();

        // VERIFY
        assertNull( diskCache.get( key ), "Item should not be in the map." );
    }

    /**
     * Verify that removeAll is prohibited.
     *
     * @throws IOException
     */
    @Test
    void testRemoveAll_notAllowed()
        throws IOException
    {
        // SETUP
        final StringWriter stringWriter = new StringWriter();
        TestLogConfigurationUtil.configureLogger( stringWriter, AbstractDiskCache.class.getName() );

        final IndexedDiskCacheAttributes diskCacheAttributes = new IndexedDiskCacheAttributes();
        diskCacheAttributes.setAllowRemoveAll( false );

        final AbstractDiskCacheTestInstance<String, String> diskCache = new AbstractDiskCacheTestInstance<>( diskCacheAttributes );

        final String cacheName = "testRemoveAll_notAllowed";
        final String key = "myKey";
        final String value = "myValue";
        final IElementAttributes elementAttributes = new ElementAttributes();
        final ICacheElement<String, String> cacheElement = new CacheElement<>( cacheName, key, value, elementAttributes );

        diskCache.update( cacheElement );

        // DO WORK
        diskCache.removeAll();
        final String result = stringWriter.toString();
        // System.out.println(result);

        // VERIFY
        assertTrue( result.indexOf( "allowRemoveAll is set to false" ) != -1, "Should say not allowed." );
        assertNotNull( diskCache.get( key ), "Item should be in the map." );
    }

    /**
     * Verify that update and get work.
     *
     * @throws IOException
     */
    @Test
    void testUpdateGet_allowed()
        throws IOException
    {
        // SETUP
        final String cacheName = "testUpdateGet_allowed";
        final IDiskCacheAttributes diskCacheAttributes = new IndexedDiskCacheAttributes();
        diskCacheAttributes.setCacheName( cacheName );

        final AbstractDiskCacheTestInstance<String, String> diskCache = new AbstractDiskCacheTestInstance<>( diskCacheAttributes );

        final String key = "myKey";
        final String value = "myValue";
        final IElementAttributes elementAttributes = new ElementAttributes();
        final ICacheElement<String, String> cacheElement = new CacheElement<>( cacheName, key, value, elementAttributes );

        diskCache.update( cacheElement );

        // DO WORK
        final ICacheElement<String, String> result = diskCache.get( key );

        // VERIFY
        //System.out.println( diskCache.getStatistics() );
        assertNotNull( result, "Item should be in the map." );
    }
}
