/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.integrationtests;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;

/**
 * Gives each test JVM a tenant of its own when Gradle runs several of them against one server (-PtestTenants).
 */
final class TestTenants {

    private static final Duration MAX_WAIT = Duration.ofMinutes(1);

    // Held until the JVM ends, which releases the lock
    private static FileLock lock;

    private TestTenants() {}

    static synchronized String reserve(final String defaultTenant) {
        final String tenants = System.getProperty("fineract.it.tenants", "");
        if (tenants.isBlank()) {
            return defaultTenant;
        }
        try {
            final Path directory = Files.createDirectories(Path.of(System.getProperty("fineract.it.tenants.lock-dir")));
            final Instant end = Instant.now().plus(MAX_WAIT);
            // A JVM that runs failed tests again can start before the previous one has ended
            while (Instant.now().isBefore(end)) {
                for (final String tenant : tenants.split(",", -1)) {
                    if (tryLock(directory.resolve(tenant + ".lock"))) {
                        return tenant;
                    }
                }
                Thread.sleep(200);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw new IllegalStateException("No free tenant in " + tenants);
    }

    private static boolean tryLock(final Path file) throws IOException {
        final FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        lock = channel.tryLock();
        if (lock == null) {
            channel.close();
        }
        return lock != null;
    }
}
