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
package org.apache.fineract.portfolio.client.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PostgreSQLClientTextSearchTest {

    // the tests do not run a query, thus the factory does not need a connection
    private final PostgreSQLClientTextSearch underTest = new PostgreSQLClientTextSearch(
            new SQLQueryFactory(PostgreSQLTemplates.DEFAULT, () -> null));

    @Test
    void supportsATextOfAtLeastThreeCharacters() {
        final Pageable pageable = PageRequest.of(0, 10);

        assertThat(underTest.supports("abc", pageable)).isTrue();
        assertThat(underTest.supports("ab", pageable)).isFalse();
        assertThat(underTest.supports("", pageable)).isFalse();
        assertThat(underTest.supports(null, pageable)).isFalse();
    }

    @Test
    void supportsOnlyTheKnownSortProperties() {
        assertThat(underTest.supports("abc", PageRequest.of(0, 10,
                Sort.by("id", "displayName", "accountNumber", "externalId", "mobileNo", "status", "activationDate", "createdDate"))))
                .isTrue();
        assertThat(underTest.supports("abc", PageRequest.of(0, 10, Sort.by("displayName", "office")))).isFalse();
    }

    @Test
    void rejectsAnUnknownSortProperty() {
        final Pageable pageable = PageRequest.of(0, 10, Sort.by("id; DROP TABLE m_client"));

        assertThatThrownBy(() -> underTest.search("abc", pageable, ".", List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}
