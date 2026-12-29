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
package org.apache.fineract.portfolio.search.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class SearchConditionsTest {

    @Test
    void restrictToKeepsOnlyTheResourcesThatCanBeRead() {
        final Set<String> readable = Set.of("CLIENT", "LOAN");

        final SearchConditions conditions = new SearchConditions("Petra", null, false, ".").restrictTo(readable::contains);

        assertThat(conditions.isClientSearch()).isTrue();
        assertThat(conditions.isLoanSeach()).isTrue();
        assertThat(conditions.isLoanTransactionSearch()).isTrue();
        assertThat(conditions.isGroupSearch()).isFalse();
        assertThat(conditions.isSavingSeach()).isFalse();
        assertThat(conditions.isShareSeach()).isFalse();
        assertThat(conditions.isClientIdentifierSearch()).isFalse();
        assertThat(conditions.isSavingTransactionSearch()).isFalse();
        assertThat(conditions.getSearchQuery()).isEqualTo("Petra");
        assertThat(conditions.getHierarchy()).isEqualTo(".");
    }

    @Test
    void restrictToDoesNotAddResourcesThatWereNotRequested() {
        final SearchConditions conditions = new SearchConditions("Petra", "groups", false, ".").restrictTo(entity -> true);

        assertThat(conditions.isGroupSearch()).isTrue();
        assertThat(conditions.isClientSearch()).isFalse();
    }

    @Test
    void restrictToWithNothingReadableSelectsNothing() {
        final SearchConditions conditions = new SearchConditions("Petra", null, false, ".").restrictTo(entity -> false);

        assertThat(conditions.isClientSearch() || conditions.isGroupSearch() || conditions.isLoanSeach() || conditions.isSavingSeach()
                || conditions.isShareSeach() || conditions.isClientIdentifierSearch() || conditions.isLoanTransactionSearch()
                || conditions.isSavingTransactionSearch()).isFalse();
    }
}
