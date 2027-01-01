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
package org.apache.fineract.infrastructure.contentstore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.fineract.infrastructure.contentstore.detector.ContentDetectorManager;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.apache.fineract.infrastructure.contentstore.policy.DefaultDeleteContentPolicy;
import org.apache.fineract.infrastructure.contentstore.policy.DefaultDownloadContentPolicy;
import org.apache.fineract.infrastructure.contentstore.policy.DefaultPostUploadContentPolicy;
import org.apache.fineract.infrastructure.contentstore.policy.DefaultPreUploadContentPolicy;
import org.apache.fineract.infrastructure.contentstore.util.ContentPathRandomizer;
import org.apache.fineract.infrastructure.contentstore.util.DefaultContentPathSanitizer;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The store keeps to the folder of the tenant on its own. The policies are mocks here, so they accept every path.
 */
class FileContentStoreLocationTest {

    private static final String OTHER_FILE = "../OtherTenant/file.txt";

    @TempDir
    private Path root;
    private Path otherFile;
    private FileContentStoreService underTest;

    @BeforeEach
    void setUp() throws IOException {
        otherFile = Files.createDirectories(root.resolve("OtherTenant")).resolve("file.txt");
        Files.writeString(otherFile, "other");
        Files.createDirectories(root.resolve("TestTenant"));

        final var filesystem = new FineractProperties.FineractContentFilesystemProperties();
        filesystem.setRootFolder(root.toString());
        final var content = new FineractProperties.FineractContentProperties();
        content.setFilesystem(filesystem);
        final var properties = new FineractProperties();
        properties.setContent(content);

        final var randomizer = mock(ContentPathRandomizer.class);
        when(randomizer.randomize()).thenReturn("random");
        underTest = new FileContentStoreService(new DefaultContentPathSanitizer(), randomizer,
                mock(DefaultDownloadContentPolicy.class), mock(DefaultPreUploadContentPolicy.class),
                mock(DefaultPostUploadContentPolicy.class), mock(DefaultDeleteContentPolicy.class), mock(ContentDetectorManager.class),
                properties);
        ThreadLocalContextUtil
                .setTenant(FineractPlatformTenant.builder().id(1L).name("Test Tenant").tenantIdentifier("test-tenant").build());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @ValueSource(strings = { OTHER_FILE, "../OtherTenant/new.txt", "../TestTenant2/new.txt", "/new-folder/new.txt" })
    void uploadStaysInTheFolderOfTheTenant(final String path) throws IOException {
        assertThatThrownBy(() -> underTest.upload(path, data(), "text/plain")).isInstanceOf(ContentPolicyException.class);

        assertThat(otherFile).hasContent("other");
        try (var files = Files.walk(root)) {
            assertThat(files.filter(Files::isRegularFile)).containsExactly(otherFile);
        }
    }

    @Test
    void downloadAndDeleteStayInTheFolderOfTheTenant() {
        assertThatThrownBy(() -> underTest.download(OTHER_FILE)).isInstanceOf(ContentPolicyException.class);
        assertThatThrownBy(() -> underTest.delete(OTHER_FILE)).hasRootCauseInstanceOf(ContentPolicyException.class);

        assertThat(otherFile).hasContent("other");
    }

    @Test
    void storesReadsAndDeletesAFileOfTheTenant() throws IOException {
        final String location = underTest.upload("documents/1/file.txt", data(), "text/plain");

        assertThat(Path.of(location)).isEqualTo(Path.of("documents", "1", "random", "file.txt"));
        try (var stored = underTest.download(location)) {
            assertThat(stored).hasContent("data");
        }
        // releases up to 1.14 stored absolute locations
        try (var stored = underTest.download(root.resolve("TestTenant").resolve(location).toString())) {
            assertThat(stored).hasContent("data");
        }
        underTest.delete(location);
        assertThat(root.resolve("TestTenant").resolve(location)).doesNotExist();
    }

    private static ByteArrayInputStream data() {
        return new ByteArrayInputStream("data".getBytes(StandardCharsets.UTF_8));
    }
}
