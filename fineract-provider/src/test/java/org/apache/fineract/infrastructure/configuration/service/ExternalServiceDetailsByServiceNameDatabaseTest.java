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
package org.apache.fineract.infrastructure.configuration.service;

import static org.apache.fineract.query.QCExternalService.cExternalService;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.configuration.data.ExternalServicesData;
import org.apache.fineract.infrastructure.configuration.exception.ExternalServiceConfigurationNotFoundException;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ExternalServicesReadPlatformServiceImpl.class)
class ExternalServiceDetailsByServiceNameDatabaseTest extends QuerydslDatabaseTest {

    private final ExternalServicesReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @ParameterizedTest
    @CsvSource({ "S3, 1, S3", "SMTP, 2, SMTP_Email_Account", "SMS, 3, MESSAGE_GATEWAY", "NOTIFICATION, 4, NOTIFICATION" })
    @Transactional
    void returnsStoredDetailsForSupportedService(final String token, final long id, final String name) {
        assertDetails(token, id, name);
    }

    @Test
    void seesMissingServiceInCallerTransactionAndRestoredServiceAfterRollback() {
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly();
            assertEquals(1L, queryFactory.update(cExternalService).set(cExternalService.name, "renamed_smtp")
                    .where(cExternalService.id.eq(2L)).execute());
            assertDetails("SMTP", 0L, null);
            assertDetails("S3", 1L, "S3");
        });
        transaction.executeWithoutResult(status -> assertDetails("SMTP", 2L, "SMTP_Email_Account"));
    }

    @Test
    @Transactional
    void ignoresNullNameAndReturnsReplacementServiceWithoutProperties() {
        assertEquals(1L, queryFactory.update(cExternalService).setNull(cExternalService.name).where(cExternalService.id.eq(1L)).execute());
        assertDetails("S3", 0L, null);

        final Long replacementId = queryFactory.insert(cExternalService).set(cExternalService.name, "S3")
                .executeWithKey(cExternalService.id);
        assertNotNull(replacementId);
        assertNotEquals(1L, replacementId);
        assertDetails("S3", replacementId, "S3");
    }

    @Test
    @Transactional
    void respectsDatabaseCollationAndReturnsStoredSpelling(@Value("${spring.datasource.platform}") final String platform) {
        final String storedName = "smtp_email_account";
        assertEquals(1L,
                queryFactory.update(cExternalService).set(cExternalService.name, storedName).where(cExternalService.id.eq(2L)).execute());
        switch (platform) {
            case "postgresql" -> assertDetails("SMTP", 0L, null);
            case "mysql" -> assertDetails("SMTP", 2L, storedName);
            default -> throw new IllegalArgumentException("Unexpected database platform " + platform);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "UNKNOWN", "", " ", "smtp", " SMTP", "SMTP ", "MESSAGE_GATEWAY", "SMTP_Email_Account" })
    @Transactional
    void rejectsUnsupportedServiceNames(final String token) {
        final ExternalServiceConfigurationNotFoundException exception = assertThrowsExactly(
                ExternalServiceConfigurationNotFoundException.class, () -> service.getExternalServiceDetailsByServiceName(token));
        assertEquals("error.msg.externalservice.servicename.invalid", exception.getGlobalisationMessageCode());
        assertArrayEquals(new Object[] { token }, exception.getDefaultUserMessageArgs());
    }

    @Test
    @Transactional
    void rejectsNullServiceName() {
        assertThrowsExactly(NullPointerException.class, () -> service.getExternalServiceDetailsByServiceName(null));
    }

    private void assertDetails(final String token, final long id, final String name) {
        final ExternalServicesData details = service.getExternalServiceDetailsByServiceName(token);
        assertNotNull(details);
        assertEquals(id, details.getId());
        assertEquals(name, details.getName());
    }
}
