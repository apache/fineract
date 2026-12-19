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

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

/**
 * The savings transaction search takes {@code orderBy} and {@code sortOrder} as two separate query parameters. A
 * request that names the columns to sort by but not the direction is sorted ascending, like every other list in
 * Fineract.
 */
class TransactionSearchRequestTest {

    @Test
    void pageable_sortsAscendingWhenOrderByHasNoSortOrder() {
        final TransactionSearchRequest request = new TransactionSearchRequest().pageable(0, 10, "transactionDate,id", null);

        assertThat(request.getPageable().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "transactionDate", "id"));
    }

    @Test
    void pageable_keepsTheRequestedSortOrder() {
        final TransactionSearchRequest request = new TransactionSearchRequest().pageable(0, 10, "id", Sort.Direction.DESC);

        assertThat(request.getPageable().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Test
    void pageable_isUnsortedWithoutOrderBy() {
        final TransactionSearchRequest request = new TransactionSearchRequest().pageable(2, 5, null, null);

        assertThat(request.getPageable().getSort().isUnsorted()).isTrue();
        assertThat(request.getPageable().getPageNumber()).isEqualTo(2);
        assertThat(request.getPageable().getPageSize()).isEqualTo(5);
    }
}
