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
package org.apache.fineract.infrastructure.dataqueries.domain;

import static org.apache.fineract.query.QMEntityDatatableCheck.mEntityDatatableCheck;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.apache.fineract.query.QMSavingsProduct.mSavingsProduct;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import com.querydsl.core.types.dsl.StringExpression;
import org.apache.fineract.infrastructure.core.data.StringEnumOptionData;
import org.apache.fineract.infrastructure.dataqueries.data.EntityDataTableChecksData;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.StatusEnum;

public final class EntityDataTableChecksProjection extends MappingProjection<EntityDataTableChecksData> {

    private static final StringExpression PRODUCT_NAME = mProductLoan.name.coalesce(mSavingsProduct.name);

    public EntityDataTableChecksProjection() {
        super(EntityDataTableChecksData.class, mEntityDatatableCheck.id, mEntityDatatableCheck.applicationTableName,
                mEntityDatatableCheck.statusEnum, mEntityDatatableCheck.xRegisteredTableName, mEntityDatatableCheck.systemDefined,
                mEntityDatatableCheck.productId, PRODUCT_NAME);
    }

    @Override
    protected EntityDataTableChecksData map(final Tuple row) {
        final String entity = row.get(mEntityDatatableCheck.applicationTableName);
        final EntityTables table = EntityTables.fromEntityName(entity);
        final StringEnumOptionData entityData = table == null ? new StringEnumOptionData(entity, entity, entity) : table.toEnumOptionData();
        return new EntityDataTableChecksData(row.get(mEntityDatatableCheck.id), entity, entityData,
                StatusEnum.toEnumOptionData(row.get(mEntityDatatableCheck.statusEnum)), row.get(mEntityDatatableCheck.xRegisteredTableName),
                row.get(mEntityDatatableCheck.systemDefined), row.get(mEntityDatatableCheck.productId), row.get(PRODUCT_NAME));
    }
}
