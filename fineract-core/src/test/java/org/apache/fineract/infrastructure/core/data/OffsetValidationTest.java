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
package org.apache.fineract.infrastructure.core.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.portfolio.search.data.TransactionSearchRequest;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class OffsetValidationTest {

    private static final String ERROR_CODE = "validation.msg.pagination.offset.must.not.be.negative";

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0, 1, 100 })
    void acceptsValidOffsets(final Integer offset) {
        final PaginationParameters pagination = PaginationParameters.builder().offset(offset).limit(7).build();
        assertThat(pagination.getOffset()).isEqualTo(offset);
        assertThat(pagination.getLimit()).isEqualTo(7);

        final SearchParameters search = SearchParameters.builder().offset(offset).limit(7).build();
        assertThat(search.getOffset()).isEqualTo(offset);
        assertThat(search.getLimit()).isEqualTo(7);
    }

    @Test
    void acceptsMissingOffsets() {
        assertThatCode(() -> PaginationParameters.builder().build()).doesNotThrowAnyException();
        assertThatCode(() -> SearchParameters.builder().build()).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, -5, Integer.MIN_VALUE })
    void rejectsNegativePaginationOffsets(final int offset) {
        assertNegativeOffset(() -> PaginationParameters.builder().offset(offset).build());
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, -5, Integer.MIN_VALUE })
    void rejectsNegativeSearchOffsets(final int offset) {
        assertNegativeOffset(() -> SearchParameters.builder().offset(offset).build());
    }

    @Test
    void rejectsNegativeTransactionSearchOffset() {
        assertNegativeOffset(() -> new TransactionSearchRequest().pageable(-1, 5, null, null));
    }

    private void assertNegativeOffset(final ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(PlatformApiDataValidationException.class, error -> {
            assertThat(error.getErrors()).hasSize(1);
            assertThat(error.getErrors().get(0).getParameterName()).isEqualTo("offset");
            assertThat(error.getErrors().get(0).getUserMessageGlobalisationCode()).isEqualTo(ERROR_CODE);
        });
    }
}
