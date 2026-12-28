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
package org.apache.fineract.infrastructure.core.domain;

import static java.util.Objects.requireNonNullElse;
import static org.apache.fineract.query.tenantstore.QTenantServerConnections.tenantServerConnections;
import static org.apache.fineract.query.tenantstore.QTenants.tenants;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import java.io.Serial;

public final class FineractPlatformTenantProjection extends MappingProjection<FineractPlatformTenant> {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final BooleanExpression AUTO_UPDATE = Expressions.booleanTemplate("{0}", tenantServerConnections.autoUpdate);
    private static final BooleanExpression REMOVE_ABANDONED = Expressions.booleanTemplate("{0}",
            tenantServerConnections.poolRemoveAbandoned);
    private static final BooleanExpression LOG_ABANDONED = Expressions.booleanTemplate("{0}", tenantServerConnections.poolLogAbandoned);
    private static final BooleanExpression TEST_ON_BORROW = Expressions.booleanTemplate("{0}", tenantServerConnections.poolTestOnBorrow);

    public FineractPlatformTenantProjection() {
        super(FineractPlatformTenant.class, tenants.id, tenants.identifier, tenants.name, tenants.timezoneId, tenantServerConnections.id,
                tenantServerConnections.schemaName, tenantServerConnections.schemaServer, tenantServerConnections.schemaServerPort,
                tenantServerConnections.schemaConnectionParameters, tenantServerConnections.schemaUsername,
                tenantServerConnections.schemaPassword, AUTO_UPDATE, tenantServerConnections.poolInitialSize,
                tenantServerConnections.poolValidationInterval, REMOVE_ABANDONED, tenantServerConnections.poolRemoveAbandonedTimeout,
                LOG_ABANDONED, tenantServerConnections.poolAbandonWhenPercentageFull, tenantServerConnections.poolMaxActive,
                tenantServerConnections.poolMinIdle, tenantServerConnections.poolMaxIdle, tenantServerConnections.poolSuspectTimeout,
                tenantServerConnections.poolTimeBetweenEvictionRunsMillis, tenantServerConnections.poolMinEvictableIdleTimeMillis,
                TEST_ON_BORROW, tenantServerConnections.readonlySchemaServer, tenantServerConnections.readonlySchemaServerPort,
                tenantServerConnections.readonlySchemaName, tenantServerConnections.readonlySchemaUsername,
                tenantServerConnections.readonlySchemaPassword, tenantServerConnections.readonlySchemaConnectionParameters,
                tenantServerConnections.masterPasswordHash);
    }

    @Override
    protected FineractPlatformTenant map(final Tuple row) {
        final FineractPlatformTenantConnection connection = new FineractPlatformTenantConnection(
                requireNonNullElse(row.get(tenantServerConnections.id), 0L), row.get(tenantServerConnections.schemaName),
                row.get(tenantServerConnections.schemaServer), row.get(tenantServerConnections.schemaServerPort),
                row.get(tenantServerConnections.schemaConnectionParameters), row.get(tenantServerConnections.schemaUsername),
                row.get(tenantServerConnections.schemaPassword), Boolean.TRUE.equals(row.get(AUTO_UPDATE)),
                poolValue(row, tenantServerConnections.poolInitialSize), poolValue(row, tenantServerConnections.poolValidationInterval),
                Boolean.TRUE.equals(row.get(REMOVE_ABANDONED)), poolValue(row, tenantServerConnections.poolRemoveAbandonedTimeout),
                Boolean.TRUE.equals(row.get(LOG_ABANDONED)), poolValue(row, tenantServerConnections.poolAbandonWhenPercentageFull),
                poolValue(row, tenantServerConnections.poolMaxActive), poolValue(row, tenantServerConnections.poolMinIdle),
                poolValue(row, tenantServerConnections.poolMaxIdle), poolValue(row, tenantServerConnections.poolSuspectTimeout),
                poolValue(row, tenantServerConnections.poolTimeBetweenEvictionRunsMillis),
                poolValue(row, tenantServerConnections.poolMinEvictableIdleTimeMillis), Boolean.TRUE.equals(row.get(TEST_ON_BORROW)),
                row.get(tenantServerConnections.readonlySchemaServer), row.get(tenantServerConnections.readonlySchemaServerPort),
                row.get(tenantServerConnections.readonlySchemaName), row.get(tenantServerConnections.readonlySchemaUsername),
                row.get(tenantServerConnections.readonlySchemaPassword),
                row.get(tenantServerConnections.readonlySchemaConnectionParameters), row.get(tenantServerConnections.masterPasswordHash));
        return new FineractPlatformTenant(row.get(tenants.id), row.get(tenants.identifier), row.get(tenants.name),
                row.get(tenants.timezoneId), connection);
    }

    private static int poolValue(final Tuple row, final NumberPath<Integer> column) {
        return requireNonNullElse(row.get(column), 0);
    }
}
