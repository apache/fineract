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
package org.apache.fineract.infrastructure.contentstore.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.TestConfiguration;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@Slf4j
@SpringBootTest
@ContextConfiguration(classes = TestConfiguration.class)
class TraversalContentPolicyTest {

    @Autowired
    private TraversalContentPolicy traversalContentPolicy;

    @Test
    void pathTraversal() {
        var paths = List.of("/tmp/../17/michael.vorburger-crepes.jpg", "../17/michael.vorburger-crepes.jpg",
                "/tmp/..//17//michael.vorburger-crepes.jpg", "/tmp/..//17/michael.vorburger-crepes.jpg",
                "..//17/michael.vorburger-crepes.jpg", "../../../../../../../../../../tmp/michael.vorburger-crepes.jpg",
                "/tmp/../../../../../../../../../../tmp/image-text-wrong-content.jsp",
                "../../../../../../../../../../tmp/image-text-wrong-content.jsp", "/test/../tmp/image-text-wrong-content.jsp");

        paths.forEach(path -> {
            log.info("Checking path: {}", path);

            var exception = assertThrows(ContentPolicyException.class, () -> {
                var ctx = ContentPolicyContext.builder().path(path).mimeType("image/jpeg").build();

                traversalContentPolicy.check(ctx);
            });

            assertThat(exception).isNotNull();

            assertThat(exception.getMessage()).startsWith("Trying to overwrite a sibling file:");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\u0085/../../b.jpg", "a\n/../../b.jpg", "a\r/../../b.jpg", "a\u2028/../../b.jpg", "a\u2029/../../b.jpg",
            "a\u0000.jpg", "a\\..\\..\\b.jpg", "a/..", ".." })
    void refusesOtherSpellingsOfARelativePath(final String path) {
        var ctx = ContentPolicyContext.builder().path(path).mimeType("image/jpeg").build();

        assertThrows(ContentPolicyException.class, () -> traversalContentPolicy.check(ctx));
    }

    @ParameterizedTest
    @ValueSource(strings = { "images/staff/1/photo.jpg", "documents/clients/1/report..final.pdf", "documents/clients/1/.hidden.pdf",
            "documents/clients/1/résumé 2026.pdf", "/tmp/fineract/DefaultDemoTenant/images/1/photo.jpg" })
    void acceptsOrdinaryNames(final String path) {
        var ctx = ContentPolicyContext.builder().path(path).mimeType("image/jpeg").build();

        assertDoesNotThrow(() -> traversalContentPolicy.check(ctx));
    }
}
