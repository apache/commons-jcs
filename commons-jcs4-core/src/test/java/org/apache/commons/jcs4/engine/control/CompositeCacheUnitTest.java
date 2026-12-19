package org.apache.commons.jcs4.engine.control;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.commons.jcs4.auxiliary.MockAuxiliaryCache;
import org.apache.commons.jcs4.engine.CacheElement;
import org.apache.commons.jcs4.engine.CompositeCacheAttributes;
import org.apache.commons.jcs4.engine.ElementAttributes;
import org.apache.commons.jcs4.engine.TestCompositeCacheAttributes;
import org.apache.commons.jcs4.engine.behavior.ICacheElement;
import org.apache.commons.jcs4.engine.behavior.ICacheType.CacheType;
import org.apache.commons.jcs4.engine.behavior.IElementAttributes;
import org.apache.commons.jcs4.engine.memory.MockMemoryCache;
import org.junit.jupiter.api.Test;

/**
 * Tests that directly engage the composite cache.
 */
class CompositeCacheUnitTest
{
    /**
     * Verify we can get some matching elements..
     *
     * @throws IOException
     */
    @Test
    void testGetMatching_Normal()
        throws IOException
    {
        // SETUP
        final int maxMemorySize = 1000;
        final String keyprefix1 = "MyPrefix1";
        final String keyprefix2 = "MyPrefix2";
        final String cacheName = "testGetMatching_Normal";
        final String memoryCacheClassName = "org.apache.commons.jcs4.engine.memory.lru.LRUMemoryCache";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(memoryCacheClassName, maxMemorySize);

        final IElementAttributes attr = new ElementAttributes();
        final CompositeCache<String, Integer> cache = new CompositeCache<>( cattr, attr );

        final MockAuxiliaryCache<String, Integer> diskMock = new MockAuxiliaryCache<>();
        diskMock.cacheType = CacheType.DISK_CACHE;
        cache.setAuxCaches(Arrays.asList(diskMock));

        // DO WORK
        final int numToInsertPrefix1 = 10;
        // insert with prefix1
        for ( int i = 0; i < numToInsertPrefix1; i++ )
        {
            final ICacheElement<String, Integer> element = new CacheElement<>( cacheName, keyprefix1 + String.valueOf( i ), Integer.valueOf( i ) );
            cache.update( element, false );
        }

        final int numToInsertPrefix2 = 50;
        // insert with prefix1
        for ( int i = 0; i < numToInsertPrefix2; i++ )
        {
            final ICacheElement<String, Integer> element = new CacheElement<>( cacheName, keyprefix2 + String.valueOf( i ), Integer.valueOf( i ) );
            cache.update( element, false );
        }

        final Map<?, ?> result1 = cache.getMatching( keyprefix1 + "\\S+" );
        final Map<?, ?> result2 = cache.getMatching( keyprefix2 + "\\S+" );

        // VERIFY
        assertEquals( numToInsertPrefix1, result1.size(), "Wrong number returned 1:" );
        assertEquals( numToInsertPrefix2, result2.size(), "Wrong number returned 2:" );
    }

    /**
     * Verify we try a disk aux on a getMatching call.
     *
     * @throws IOException
     */
    @Test
    void testGetMatching_NotOnDisk()
        throws IOException
    {
        // SETUP
        final int maxMemorySize = 0;
        final String cacheName = "testGetMatching_NotOnDisk";
        final String memoryCacheClassName = "org.apache.commons.jcs4.engine.memory.lru.LRUMemoryCache";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(memoryCacheClassName, maxMemorySize)
                .withCacheName(cacheName);

        final IElementAttributes attr = new ElementAttributes();

        final CompositeCache<String, Integer> cache = new CompositeCache<>( cattr, attr );

        final MockAuxiliaryCache<String, Integer> diskMock = new MockAuxiliaryCache<>();
        diskMock.cacheType = CacheType.DISK_CACHE;
        cache.setAuxCaches(Arrays.asList(diskMock));

        // DO WORK
        cache.getMatching( "junk" );

        // VERIFY
        assertEquals( 1, diskMock.getMatchingCallCount, "Wrong number of calls" );
    }

    /**
     * Verify we try a remote  aux on a getMatching call.
     *
     * @throws IOException
     */
    @Test
    void testGetMatching_NotOnRemote()
        throws IOException
    {
        // SETUP
        final int maxMemorySize = 0;
        final String cacheName = "testGetMatching_NotOnDisk";
        final String memoryCacheClassName = "org.apache.commons.jcs4.engine.memory.lru.LRUMemoryCache";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(memoryCacheClassName, maxMemorySize)
                .withCacheName(cacheName);

        final IElementAttributes attr = new ElementAttributes();

        final CompositeCache<String, Integer> cache = new CompositeCache<>( cattr, attr );

        final MockAuxiliaryCache<String, Integer> diskMock = new MockAuxiliaryCache<>();
        diskMock.cacheType = CacheType.REMOTE_CACHE;
        cache.setAuxCaches(Arrays.asList(diskMock));

        // DO WORK
        cache.getMatching( "junk" );

        // VERIFY
        assertEquals( 1, diskMock.getMatchingCallCount, "Wrong number of calls" );
    }

    /**
     * Verify that the freeMemoryElements method on the memory cache is called on shutdown if there
     * is a disk cache.
     *
     * @throws IOException
     */
    @Test
    void testShutdownMemoryFlush()
        throws IOException
    {
        // SETUP
        final String cacheName = "testCacheName";
        final String mockMemoryCacheClassName = "org.apache.commons.jcs4.engine.memory.MockMemoryCache";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(mockMemoryCacheClassName, 100);

        final IElementAttributes attr = new ElementAttributes();
        final CompositeCache<String, Integer> cache = new CompositeCache<>( cattr, attr );

        final MockAuxiliaryCache<String, Integer> diskMock = new MockAuxiliaryCache<>();
        diskMock.cacheType = CacheType.DISK_CACHE;
        cache.setAuxCaches(Arrays.asList(diskMock));

        // DO WORK
        final int numToInsert = 10;
        for ( int i = 0; i < numToInsert; i++ )
        {
            final ICacheElement<String, Integer> element = new CacheElement<>( cacheName, String.valueOf( i ), Integer.valueOf( i ) );
            cache.update( element, false );
        }

        cache.dispose();

        // VERIFY
        final MockMemoryCache<String, Integer> memoryCache = (MockMemoryCache<String, Integer>) cache.getMemoryCache();
        assertEquals( numToInsert, memoryCache.lastNumberOfFreedElements, "Wrong number freed." );
    }

    /**
     * Verify that the freeMemoryElements method on the memory cache is NOT called on shutdown if
     * there is NOT a disk cache.
     *
     * @throws IOException
     */
    @Test
    void testShutdownMemoryFlush_noDisk()
        throws IOException
    {
        // SETUP
        final String cacheName = "testCacheName";
        final String mockMemoryCacheClassName = "org.apache.commons.jcs4.engine.memory.MockMemoryCache";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(mockMemoryCacheClassName, 100);

        final IElementAttributes attr = new ElementAttributes();
        final CompositeCache<String, Integer> cache = new CompositeCache<>( cattr, attr );

        final MockAuxiliaryCache<String, Integer> diskMock = new MockAuxiliaryCache<>();
        diskMock.cacheType = CacheType.REMOTE_CACHE;
        cache.setAuxCaches(Arrays.asList(diskMock));

        // DO WORK
        final int numToInsert = 10;
        for ( int i = 0; i < numToInsert; i++ )
        {
            final ICacheElement<String, Integer> element = new CacheElement<>( cacheName, String.valueOf( i ), Integer.valueOf( i ) );
            cache.update( element, false );
        }

        cache.dispose();

        // VERIFY
        final MockMemoryCache<String, Integer> memoryCache = (MockMemoryCache<String, Integer>) cache.getMemoryCache();
        assertEquals( 0, memoryCache.lastNumberOfFreedElements, "Wrong number freed." );
    }

    /**
     * Verify that concurrent updateIfAbsent calls for the same key allow only one winner.
     *
     * @throws Exception if an unexpected error occurs
     */
    @Test
    void testUpdateIfAbsentConcurrent()
        throws Exception
    {
        final String cacheName = "testUpdateIfAbsentConcurrent";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(
                    "org.apache.commons.jcs4.engine.memory.lru.LRUMemoryCache", 1000);
        final IElementAttributes attr = new ElementAttributes();
        final CompositeCache<String, String> cache = new CompositeCache<>( cattr, attr );

        final int threads = 6;
        final int rounds = 200;
        final ExecutorService executor = Executors.newFixedThreadPool( threads );
        try
        {
            for ( int round = 0; round < rounds; round++ )
            {
                final String key = "concurrent-key-" + round;
                final CyclicBarrier barrier = new CyclicBarrier( threads );
                final AtomicInteger successes = new AtomicInteger();
                final AtomicInteger conflicts = new AtomicInteger();
                final AtomicReference<String> winningValue = new AtomicReference<>();
                final List<Future<?>> futures = new ArrayList<>( threads );

                for ( int t = 0; t < threads; t++ )
                {
                    final String candidateValue = "val-" + round + "-" + t;
                    futures.add( executor.submit( () -> {
                        final ICacheElement<String, String> element =
                            new CacheElement<>( cacheName, key, candidateValue, attr );
                        barrier.await( 5, TimeUnit.SECONDS );
                        if ( cache.updateIfAbsent( element ) )
                        {
                            successes.incrementAndGet();
                            winningValue.set( candidateValue );
                        }
                        else
                        {
                            conflicts.incrementAndGet();
                        }
                        return null;
                    } ) );
                }

                for ( final Future<?> future : futures )
                {
                    future.get( 10, TimeUnit.SECONDS );
                }

                assertEquals( 1, successes.get(), "Exactly one updateIfAbsent call should succeed for key " + key );
                assertEquals( threads - 1, conflicts.get(), "All other updateIfAbsent calls should return false for key " + key );
                final ICacheElement<String, String> stored = cache.get( key );
                assertNotNull( stored );
                assertEquals( winningValue.get(), stored.value(), "Cached value should match the single winner" );
            }
        }
        finally
        {
            executor.shutdownNow();
            assertTrue( executor.awaitTermination( 5, TimeUnit.SECONDS ), "Executor did not terminate cleanly" );
            cache.dispose();
        }
    }

    /**
     * Verify updateIfAbsent validates null inputs, preserves existing values,
     * and handles keys whose hashCode is Integer.MIN_VALUE.
     *
     * @throws IOException if an unexpected I/O error occurs
     */
    @Test
    void testUpdateIfAbsentEdgeCases()
        throws IOException
    {
        final String cacheName = "testUpdateIfAbsentEdgeCases";
        final CompositeCacheAttributes cattr = TestCompositeCacheAttributes
                .withMemoryCacheNameAndMaxObjects(
                    "org.apache.commons.jcs4.engine.memory.lru.LRUMemoryCache", 100);
        final IElementAttributes attr = new ElementAttributes();
        final CompositeCache<Object, String> cache = new CompositeCache<>( cattr, attr );
        try
        {
            assertThrows( NullPointerException.class, () -> cache.updateIfAbsent( null ) );
            assertThrows( NullPointerException.class, () -> cache.updateIfAbsent(
                new CacheElement<>( cacheName, null, "v", attr ) ) );

            final Object minHashKey = new Object()
            {
                @Override
                public int hashCode()
                {
                    return Integer.MIN_VALUE;
                }
            };
            assertTrue( cache.updateIfAbsent( new CacheElement<>( cacheName, minHashKey, "first", attr ) ) );
            assertFalse( cache.updateIfAbsent( new CacheElement<>( cacheName, minHashKey, "second", attr ) ) );
            final ICacheElement<Object, String> stored = cache.get( minHashKey );
            assertNotNull( stored );
            assertEquals( "first", stored.value() );
        }
        finally
        {
            cache.dispose();
        }
    }
}
