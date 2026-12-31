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
package org.apache.fineract.infrastructure.dataqueries.service;

import java.time.Duration;
import java.util.regex.Pattern;
import org.apache.fineract.TestConfiguration;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.security.exception.SqlValidationException;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(classes = TestConfiguration.class)
public class SqlValidatorTest {

    private final SqlValidator sqlValidator;
    private final FineractProperties properties;

    @Autowired
    public SqlValidatorTest(final SqlValidator sqlValidator, final FineractProperties properties) {
        this.sqlValidator = sqlValidator;
        this.properties = properties;
    }

    @Test
    public void testSingleDashInParameterName() {
        final String paramToValidate = "Loan Report - Active";
        Assertions.assertDoesNotThrow(() -> sqlValidator.validate(paramToValidate));
    }

    @Test
    public void testCommentInjectionAttempt() {
        final String paramToValidate = "Loan Report -- Active";
        Assertions.assertThrows(SqlValidationException.class, () -> sqlValidator.validate(paramToValidate));
    }

    /**
     * The time a pattern needs must not explode with the length of the value.
     */
    @ParameterizedTest
    @ValueSource(strings = { "a", "1", " ", "and", "or ", "| ", "a=", "aa=", "and a", "sleep", "sleep(1", "and sleep(1 ", "order by ",
            "order by 1,", ";", ";drop", " #", " -", "x ", "[\"a(" })
    public void testLongValuesAreCheckedInAShortTime(final String part) {
        final String value = part.repeat(4000 / part.length()) + "!";
        for (final var pattern : properties.getSqlValidation().getPatterns()) {
            final Pattern compiled = Pattern.compile(pattern.getPattern(), Pattern.DOTALL);
            Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), () -> compiled.matcher(value).matches(), pattern.getName());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "x or 1=1", "x' or '1'='1", "x and sleep(5)", "x | pg_sleep(5)", "id order by 1", "x union select null",
            "x; drop table y", "x /* y", "x #" })
    public void testInjectionAttempts(final String value) {
        Assertions.assertThrows(SqlValidationException.class, () -> sqlValidator.validate(value));
    }
}
