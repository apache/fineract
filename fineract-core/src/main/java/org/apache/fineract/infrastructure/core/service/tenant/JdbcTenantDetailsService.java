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
package org.apache.fineract.infrastructure.core.service.tenant;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.fineract.query.tenantstore.QTenantServerConnections.tenantServerConnections;
import static org.apache.fineract.query.tenantstore.QTenants.tenants;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.spring.SpringExceptionTranslator;
import java.sql.Connection;
import java.util.List;
import javax.sql.DataSource;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantProjection;
import org.apache.fineract.infrastructure.security.exception.InvalidTenantIdentifierException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * A JDBC implementation of {@link TenantDetailsService} for loading a tenants details by a
 * <code>tenantIdentifier</code>.
 */
@Service("tenantDetailsService")
public class JdbcTenantDetailsService implements TenantDetailsService {

    private final JdbcTemplate jdbcTemplate;
    private final Configuration configuration;

    public JdbcTenantDetailsService(@Qualifier("hikariTenantDataSource") final DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.configuration = new Configuration(SQLTemplates.DEFAULT);
        configuration.setExceptionTranslator(new SpringExceptionTranslator((task, sql, cause) -> {
            final DataAccessException translated = jdbcTemplate.getExceptionTranslator().translate("loadTenantById", sql, cause);
            return translated != null ? translated : new UncategorizedSQLException("loadTenantById", sql, cause);
        }));
    }

    @Override
    @Cacheable(value = "tenantsById")
    public FineractPlatformTenant loadTenantById(final String tenantIdentifier) {
        if (isBlank(tenantIdentifier)) {
            throw new IllegalArgumentException("tenantIdentifier cannot be blank");
        }
        try {
            final List<FineractPlatformTenant> tenantsByIdentifier = jdbcTemplate
                    .execute((final Connection connection) -> new SQLQuery<>(connection, configuration)
                            .select(new FineractPlatformTenantProjection()).from(tenants).leftJoin(tenantServerConnections)
                            .on(tenants.oltpId.eq(tenantServerConnections.id)).where(tenants.identifier.eq(tenantIdentifier)).fetch());
            return DataAccessUtils.requiredSingleResult(tenantsByIdentifier);
        } catch (final EmptyResultDataAccessException e) {
            throw new InvalidTenantIdentifierException("The tenant identifier: " + tenantIdentifier + " is not valid.", e);
        }
    }

    @Override
    public List<FineractPlatformTenant> findAllTenants() {
        final TenantMapper rm = new TenantMapper(false);
        final String sql = "select  " + rm.schema();

        final List<FineractPlatformTenant> fineractPlatformTenants = this.jdbcTemplate.query(sql, rm); // NOSONAR
        return fineractPlatformTenants;
    }
}
