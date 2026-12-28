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
package org.apache.fineract.organisation.provisioning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCategoryData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link ProvisioningCategoryReadPlatformService#retrieveAllProvisionCategories()} through the Spring proxy
 * against a real database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the
 * service is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ProvisioningCategoryReadPlatformServiceImpl.class)
class ProvisioningCategoryReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private final ProvisioningCategoryReadPlatformService service;

    @Test
    void retrievesSeededCategoriesInIdOrder() {
        final List<ProvisioningCategoryData> categories = service.retrieveAllProvisionCategories();

        assertThat(categories)
                .extracting(ProvisioningCategoryData::getId, ProvisioningCategoryData::getCategoryName,
                        ProvisioningCategoryData::getCategoryDescription)
                .containsExactly(tuple(1L, "STANDARD", "Punctual Payment without any dues"),
                        tuple(2L, "SUB-STANDARD", "Principal and/or Interest overdue by x days"),
                        tuple(3L, "DOUBTFUL", "Principal and/or Interest overdue by x days and less than y"),
                        tuple(4L, "LOSS", "Principal and/or Interest overdue by y days"));
    }
}
