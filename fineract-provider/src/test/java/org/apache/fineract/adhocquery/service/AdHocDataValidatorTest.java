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
package org.apache.fineract.adhocquery.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AdHocDataValidatorTest {

    private AdHocDataValidator validator;

    @BeforeEach
    void setUp() {
        validator = new AdHocDataValidator(new FromJsonHelper());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0L, -3L })
    void validateForCreate_shouldRejectNonPositiveReportRunEvery(final long invalidInterval) {
        final String json = """
                {
                  "name": "Test query",
                  "query": "SELECT id FROM m_client",
                  "tableName": "m_client",
                  "tableFields": "id",
                  "reportRunFrequency": 5,
                  "reportRunEvery": %d
                }
                """.formatted(invalidInterval);

        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        assertTrue(
                ex.getErrors().stream().anyMatch(error -> AdHocDataValidator.REPORT_RUN_EVERY.equals(error.getParameterName())));
    }

    @Test
    void validateForCreate_shouldAcceptPositiveReportRunEvery() {
        final String json = """
                {
                  "name": "Test query",
                  "query": "SELECT id FROM m_client",
                  "tableName": "m_client",
                  "tableFields": "id",
                  "reportRunFrequency": 5,
                  "reportRunEvery": 3
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForCreate_shouldAcceptNullReportRunEvery() {
        final String json = """
                {
                  "name": "Test query",
                  "query": "SELECT id FROM m_client",
                  "tableName": "m_client",
                  "tableFields": "id",
                  "reportRunFrequency": 1
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForUpdate_shouldRejectZeroReportRunEvery() {
        final String json = """
                {
                  "reportRunFrequency": 5,
                  "reportRunEvery": 0
                }
                """;

        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(json));

        assertTrue(ex.getErrors().stream()
                .anyMatch(error -> AdHocDataValidator.REPORT_RUN_EVERY.equals(error.getParameterName())));
    }

    @Test
    void validateForCreate_shouldAcceptMaxIntegerReportRunEvery() {
        final String json = """
                {
                  "name": "Test query",
                  "query": "SELECT id FROM m_client",
                  "tableName": "m_client",
                  "tableFields": "id",
                  "reportRunFrequency": 5,
                  "reportRunEvery": 2147483647
                }
                """;

        assertDoesNotThrow(() -> validator.validateForCreate(json));
    }

    @Test
    void validateForCreate_shouldRejectReportRunEveryAboveMaxInteger() {
        final String json = """
                {
                  "name": "Test query",
                  "query": "SELECT id FROM m_client",
                  "tableName": "m_client",
                  "tableFields": "id",
                  "reportRunFrequency": 5,
                  "reportRunEvery": 2147483648
                }
                """;

        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(json));

        assertTrue(ex.getErrors().stream()
                .anyMatch(error -> AdHocDataValidator.REPORT_RUN_EVERY.equals(error.getParameterName())));
    }

    @Test
    void validateForUpdate_shouldRejectReportRunEveryAboveMaxInteger() {
        final String json = """
                {
                  "reportRunFrequency": 5,
                  "reportRunEvery": 2147483648
                }
                """;

        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate(json));

        assertTrue(ex.getErrors().stream()
                .anyMatch(error -> AdHocDataValidator.REPORT_RUN_EVERY.equals(error.getParameterName())));
    }
}
