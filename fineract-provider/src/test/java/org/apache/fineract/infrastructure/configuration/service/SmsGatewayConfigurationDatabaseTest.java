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
/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.infrastructure.configuration.service;

import static org.apache.fineract.query.QCExternalService.cExternalService;
import static org.apache.fineract.query.QCExternalServiceProperties.cExternalServiceProperties;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.SQLException;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.campaigns.sms.data.MessageGatewayConfigurationData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ExternalServicesPropertiesReadPlatformServiceImpl.class)
class SmsGatewayConfigurationDatabaseTest extends QuerydslDatabaseTest {

    private final ExternalServicesPropertiesReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;

    @Test
    @Transactional
    void readsOnlyGatewayPropertiesAndMatchesNamesIgnoringCase() {
        final Long gatewayId = clearGatewayProperties();
        insertProperty(gatewayId, "Host_Name", "gateway.example");
        insertProperty(gatewayId, "PORT_NUMBER", "8443");
        insertProperty(gatewayId, "end_Point", "/send");
        insertProperty(gatewayId, "Tenant_App_Key", "synthetic-app-key");
        insertProperty(gatewayId, "unknown", "ignored");
        insertProperty(serviceId("S3"), "port_number", "unrelated");

        assertEquals(configuration("gateway.example", 8443, "/send", "synthetic-app-key"), service.getSMSGateway());
    }

    @Test
    @Transactional
    void returnsDefaultsForAbsentPropertiesAndAcceptsRepeatedNames() {
        final Long gatewayId = clearGatewayProperties();
        assertEquals(configuration(null, 9191, null, null), service.getSMSGateway());

        insertProperty(gatewayId, "host_name", "gateway.example");
        assertEquals(configuration("gateway.example", 9191, null, null), service.getSMSGateway());
        insertProperty(gatewayId, "host_name", "gateway.example");
        assertEquals(configuration("gateway.example", 9191, null, null), service.getSMSGateway());
    }

    @Test
    @Transactional
    void preservesNullAndEmptyValuesAndReadsNullPortAsZero() {
        final Long gatewayId = clearGatewayProperties();
        insertProperty(gatewayId, "host_name", null);
        insertProperty(gatewayId, "end_point", "");
        insertProperty(gatewayId, "tenant_app_key", "");
        insertProperty(gatewayId, "port_number", null);

        assertEquals(configuration(null, 0, "", ""), service.getSMSGateway());
    }

    @ParameterizedTest
    @ValueSource(strings = { "12.5", " 8080 ", "", "invalid", "2147483648" })
    @Transactional
    void preservesJdbcPortConversion(final String portText) {
        final Long gatewayId = clearGatewayProperties();
        insertProperty(gatewayId, "port_number", portText);
        final SQLBindings port = queryFactory.select(cExternalServiceProperties.value).from(cExternalServiceProperties)
                .where(cExternalServiceProperties.externalServiceId.eq(gatewayId), cExternalServiceProperties.name.eq("port_number"))
                .getSQL();
        final Integer expected;
        try {
            expected = jdbcTemplate.queryForObject(port.getSQL(), (rs, rowNum) -> rs.getInt(1), port.getNullFriendlyBindings().toArray());
        } catch (final DataAccessException conversionFailure) {
            final SQLException expectedCause = assertInstanceOf(SQLException.class, conversionFailure.getCause());
            final DataAccessException gatewayFailure = assertThrowsExactly(conversionFailure.getClass(), service::getSMSGateway);
            final SQLException actualCause = assertInstanceOf(SQLException.class, gatewayFailure.getCause());
            assertEquals(expectedCause.getSQLState(), actualCause.getSQLState(), "SQLState");
            assertEquals(expectedCause.getErrorCode(), actualCause.getErrorCode(), "JDBC vendor error code");
            return;
        }
        assertEquals(expected.intValue(), service.getSMSGateway().portNumber());
    }

    @Test
    void readsCommittedSeedAndParticipatesInCallerRollback() {
        final MessageGatewayConfigurationData committed = service.getSMSGateway();
        assertEquals("localhost", committed.hostName());
        assertEquals(9191, committed.portNumber());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            final Long gatewayId = clearGatewayProperties();
            insertProperty(gatewayId, "port_number", "4343");
            assertEquals(configuration(null, 4343, null, null), service.getSMSGateway());
            status.setRollbackOnly();
        });
        assertEquals(committed, service.getSMSGateway());
    }

    private Long clearGatewayProperties() {
        final Long gatewayId = serviceId("MESSAGE_GATEWAY");
        queryFactory.delete(cExternalServiceProperties).where(cExternalServiceProperties.externalServiceId.eq(gatewayId)).execute();
        return gatewayId;
    }

    private Long serviceId(final String name) {
        return queryFactory.select(cExternalService.id).from(cExternalService).where(cExternalService.name.eq(name)).fetchOne();
    }

    private void insertProperty(final Long serviceId, final String name, final String value) {
        queryFactory.insert(cExternalServiceProperties)
                .columns(cExternalServiceProperties.externalServiceId, cExternalServiceProperties.name, cExternalServiceProperties.value)
                .values(serviceId, name, value).execute();
    }

    private static MessageGatewayConfigurationData configuration(final String host, final int port, final String endpoint,
            final String appKey) {
        return new MessageGatewayConfigurationData(null, null, host, port, endpoint, null, null, false, appKey);
    }
}
