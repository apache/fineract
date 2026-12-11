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
package org.apache.fineract.infrastructure.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * A list API request without a limit gets the default page limit. A limit of more than the maximum, or of 0 or less,
 * gets the maximum page limit.
 */
class SearchParametersTest {

    @Test
    void pageLimit_givesTheDefaultPageLimitWhenTheRequestHasNoLimit() {
        assertThat(SearchParameters.pageLimit(null)).isEqualTo(SearchParameters.DEFAULT_PAGE_LIMIT).isEqualTo(10);
    }

    @Test
    void pageLimit_keepsALimitFromOneToTheMaximum() {
        assertThat(SearchParameters.pageLimit(1)).isEqualTo(1);
        assertThat(SearchParameters.pageLimit(50)).isEqualTo(50);
        assertThat(SearchParameters.pageLimit(100)).isEqualTo(SearchParameters.MAX_PAGE_LIMIT).isEqualTo(100);
    }

    @Test
    void pageLimit_givesTheMaximumForALargerLimit() {
        assertThat(SearchParameters.pageLimit(101)).isEqualTo(100);
        assertThat(SearchParameters.pageLimit(Integer.MAX_VALUE)).isEqualTo(100);
    }

    @Test
    void pageLimit_givesTheMaximumForALimitOfZeroOrLess() {
        assertThat(SearchParameters.pageLimit(0)).isEqualTo(100);
        assertThat(SearchParameters.pageLimit(-1)).isEqualTo(100);
    }

    @Test
    void pagedRequest_usesThePageLimitForItsPageSize() {
        final PagedRequest<Object> request = new PagedRequest<>();
        assertThat(request.toPageable().getPageSize()).isEqualTo(10);
        request.setSize(500);
        assertThat(request.toPageable().getPageSize()).isEqualTo(100);
        request.setSize(0);
        assertThat(request.toPageable().getPageSize()).isEqualTo(100);
    }
}
