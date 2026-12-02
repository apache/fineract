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

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCategoryData;
import org.apache.fineract.query.QMProvisionCategory;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProvisioningCategoryReadPlatformServiceImpl implements ProvisioningCategoryReadPlatformService {

    protected final SQLQueryFactory queryFactory;
    protected final QMProvisionCategory pc = new QMProvisionCategory("pc");

    @Override
    public List<ProvisioningCategoryData> retrieveAllProvisionCategories() {
        // User is already authenticated by API. So we no need to check again
        // here
        final List<Tuple> rows = this.queryFactory.select(pc.id, pc.categoryName, pc.description).from(pc).orderBy(pc.id.asc()).fetch();
        final List<ProvisioningCategoryData> result = new ArrayList<>(rows.size());
        for (final Tuple row : rows) {
            result.add(new ProvisioningCategoryData().setId(row.get(pc.id)).setCategoryName(row.get(pc.categoryName))
                    .setCategoryDescription(row.get(pc.description)));
        }
        return result;
    }

}
