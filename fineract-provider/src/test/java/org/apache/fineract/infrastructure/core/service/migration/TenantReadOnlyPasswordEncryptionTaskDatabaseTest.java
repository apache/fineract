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
package org.apache.fineract.infrastructure.core.service.migration;

import static org.apache.fineract.query.tenantstore.QTenantServerConnections.tenantServerConnections;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import com.querydsl.core.Tuple;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import javax.sql.DataSource;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.MockDatabaseConnection;
import liquibase.database.core.MockDatabase;
import liquibase.database.core.MySQLDatabase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.integration.spring.SpringLiquibase;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.config.FineractProperties.FineractDatabaseProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabasePasswordEncryptor;
import org.apache.fineract.test.database.DatabaseContainerTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;

@Isolated
@DirtiesContext
@TestInstance(Lifecycle.PER_CLASS)
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@SpringJUnitConfig(TenantReadOnlyPasswordEncryptionTaskDatabaseTest.TestConfig.class)
class TenantReadOnlyPasswordEncryptionTaskDatabaseTest extends DatabaseContainerTest {

    private static final String ENCRYPTOR_FIELD = "databasePasswordEncryptor";

    private final DataSource dataSource;
    private final TenantReadOnlyPasswordEncryptionTask task;
    private final DatabasePasswordEncryptor encryptor;

    private Database database;
    private Connection connection;
    private SQLQueryFactory queries;

    @Import({ TenantPasswordEncryptionTask.class, TenantReadOnlyPasswordEncryptionTask.class })
    static class TestConfig implements DisposableBean {

        private final Object previous = ReflectionTestUtils.getField(TenantPasswordEncryptionTask.class, ENCRYPTOR_FIELD);
        private final Object previousReadOnly = ReflectionTestUtils.getField(TenantReadOnlyPasswordEncryptionTask.class, ENCRYPTOR_FIELD);
        private final DatabasePasswordEncryptor encryptor = new DatabasePasswordEncryptor(properties());

        @Bean
        DataSource dataSource(@Value("${spring.datasource.url}") final String url,
                @Value("${spring.datasource.username}") final String username,
                @Value("${spring.datasource.password}") final String password) {
            return new DriverManagerDataSource(url, username, password);
        }

        @Bean
        DatabasePasswordEncryptor encryptor() {
            return encryptor;
        }

        private static FineractProperties properties() {
            final FineractDatabaseProperties databaseProperties = new FineractDatabaseProperties();
            databaseProperties.setDefaultMasterPassword("test-store-master");
            final FineractProperties properties = new FineractProperties();
            properties.setDatabase(databaseProperties);
            return properties;
        }

        @Override
        public void destroy() {
            restoreEncryptor(TenantPasswordEncryptionTask.class, previous);
            restoreEncryptor(TenantReadOnlyPasswordEncryptionTask.class, previousReadOnly);
        }

        private void restoreEncryptor(final Class<?> taskClass, final Object original) {
            if (ReflectionTestUtils.getField(taskClass, ENCRYPTOR_FIELD) == encryptor) {
                ReflectionTestUtils.setField(taskClass, ENCRYPTOR_FIELD, original);
            }
        }
    }

    @BeforeAll
    void migrateStore(@Value("${spring.datasource.platform}") final String platform) throws Exception {
        final SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(dataSource);
        liquibase.setResourceLoader(new DefaultResourceLoader());
        liquibase.setChangeLog("classpath:/querydsl-test-fixtures/db/changelog/querydsl-tenant-store.xml");
        liquibase.setContexts(platform + ",tenant_store_db");
        liquibase.setDatabaseChangeLogTable("tenant_store_changelog");
        liquibase.setDatabaseChangeLogLockTable("tenant_store_changelog_lock");
        liquibase.afterPropertiesSet();
    }

    @BeforeEach
    void openStore() throws Exception {
        connection = dataSource.getConnection();
        database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
        database.setAutoCommit(false);
        assertEquals(System.getProperty("fineract.test.database", "postgresql"),
                connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT));
        queries = queryFactory(connection);
        assertTrue(queries.selectOne().from(tenantServerConnections).fetch().isEmpty());
    }

    private SQLQueryFactory queryFactory(final Connection store) {
        return new SQLQueryFactory(database instanceof MySQLDatabase ? MySQLTemplates.DEFAULT : PostgreSQLTemplates.DEFAULT, () -> store);
    }

    @AfterEach
    void closeStore() throws Exception {
        try (Connection jdbc = connection; Database store = database) {
            if (jdbc != null && store != null) {
                store.rollback();
            }
        } finally {
            database = null;
            connection = null;
            queries = null;
        }
    }

    @Test
    void encryptsOnlyNonemptyReadOnlyPasswordsAndReusesOneHash() throws Exception {
        insert(11L, null, "null-hash");
        insert(12L, "", "empty-hash");
        task.execute(database);
        assertUnchanged(11L, null, "null-hash");
        assertUnchanged(12L, "", "empty-hash");

        insert(13L, "first", "existing");
        insert(14L, "second", null);
        insert(15L, "   ", "spaces");
        task.execute(database);
        final String hash = assertEncryptedAndGetHash(queries, 13L, "first");
        assertEquals(hash, assertEncryptedAndGetHash(queries, 14L, "second"));
        if (database instanceof MySQLDatabase) {
            assertUnchanged(15L, "   ", "spaces");
        } else {
            assertEquals(hash, assertEncryptedAndGetHash(queries, 15L, "   "));
        }
        assertUnchanged(11L, null, "null-hash");
        assertUnchanged(12L, "", "empty-hash");
    }

    @Test
    void encryptsNewAndPreviouslyEncryptedPasswordsOnRepeatExecution() throws Exception {
        insert(1L, null, null);
        insert(2L, "existing", null);
        task.execute(database);
        assertEncryptedAndGetHash(queries, 2L, "existing");
        final String firstCiphertext = row(queries, 2L).get(tenantServerConnections.readonlySchemaPassword);
        changePassword(1L, "default");
        task.execute(database);
        assertEquals(assertEncryptedAndGetHash(queries, 1L, "default"), assertEncryptedAndGetHash(queries, 2L, firstCiphertext));
    }

    @Test
    void rechecksTheCurrentPasswordAtWriteTimeWithoutComparingItToTheSelectedValue() throws Exception {
        insert(21L, "clear", "before");
        insert(22L, "empty", "before");
        insert(23L, "delete", "before");
        insert(24L, "replace", "before");
        insert(25L, "other", "before");
        final DatabasePasswordEncryptor changing = spy(encryptor);
        doAnswer(invocation -> {
            final String selected = invocation.getArgument(0);
            switch (selected) {
                case "clear" -> changePassword(21L, null);
                case "empty" -> changePassword(22L, "");
                case "delete" -> queries.delete(tenantServerConnections).where(tenantServerConnections.id.eq(23L)).execute();
                case "replace" -> changePassword(24L, "changed");
                default -> assertEquals("other", selected);
            }
            return invocation.callRealMethod();
        }).when(changing).encrypt(anyString());
        validateAndExecuteWith(changing);
        assertUnchanged(21L, null, "before");
        assertUnchanged(22L, "", "before");
        assertNull(row(queries, 23L));
        assertEquals(assertEncryptedAndGetHash(queries, 24L, "replace"), assertEncryptedAndGetHash(queries, 25L, "other"));
    }

    private void changePassword(final long id, final String password) {
        queries.update(tenantServerConnections).set(tenantServerConnections.readonlySchemaPassword, password)
                .where(tenantServerConnections.id.eq(id)).execute();
    }

    @Test
    void leavesVisibilityCommitAndRollbackToLiquibase() throws Exception {
        insert(31L, "uncommitted", null);
        task.execute(database);
        assertEncryptedAndGetHash(queries, 31L, "uncommitted");
        connection.rollback();
        assertNull(row(queries, 31L));

        insert(32L, "committed", "before");
        connection.commit();
        try {
            task.execute(database);
            assertEncryptedAndGetHash(queries, 32L, "committed");
            try (Connection other = dataSource.getConnection()) {
                final SQLQueryFactory otherQueries = queryFactory(other);
                assertEquals("before", row(otherQueries, 32L).get(tenantServerConnections.masterPasswordHash));
                connection.commit();
                assertEncryptedAndGetHash(otherQueries, 32L, "committed");
            }
        } finally {
            deleteCommittedRows(32L);
        }
    }

    @Test
    void allowsRollbackAndRetryAfterTheSecondEncryptionFails() throws Exception {
        insert(41L, "one", null);
        insert(42L, "two", null);
        connection.commit();
        try {
            final DatabasePasswordEncryptor failing = spy(encryptor);
            final IllegalStateException cause = new IllegalStateException("Simulated encryption failure");
            doCallRealMethod().doThrow(cause).when(failing).encrypt(anyString());
            final CustomChangeException failure = assertThrows(CustomChangeException.class, () -> validateAndExecuteWith(failing));
            assertEquals("Unexpected error while encrypting tenant read-only database passwords", failure.getMessage());
            assertSame(cause, failure.getCause());
            assertEquals(1L, queries.select(tenantServerConnections.masterPasswordHash.count()).from(tenantServerConnections).fetchOne());
            connection.rollback();
            assertUnchanged(41L, "one", null);
            assertUnchanged(42L, "two", null);
            task.execute(database);
            assertEquals(assertEncryptedAndGetHash(queries, 41L, "one"), assertEncryptedAndGetHash(queries, 42L, "two"));
        } finally {
            deleteCommittedRows(41L, 42L);
        }
    }

    @Test
    void preservesTheSqlExceptionWhenTheCiphertextExceedsTheColumnSize() throws Exception {
        insert(51L, "short", "before");
        final DatabasePasswordEncryptor oversized = spy(encryptor);
        doReturn("x".repeat(256)).when(oversized).encrypt("short");
        final CustomChangeException failure = assertThrows(CustomChangeException.class, () -> validateAndExecuteWith(oversized));
        assertEquals("Failed to encrypt tenant read-only database passwords", failure.getMessage());
        assertInstanceOf(SQLException.class, failure.getCause());
        connection.rollback();
        assertNull(row(queries, 51L));
    }

    private void validateAndExecuteWith(final DatabasePasswordEncryptor replacement) throws CustomChangeException {
        ReflectionTestUtils.setField(TenantReadOnlyPasswordEncryptionTask.class, ENCRYPTOR_FIELD, replacement);
        try {
            assertEquals(replacement == null, task.validate(database).hasErrors());
            task.execute(database);
        } finally {
            ReflectionTestUtils.setField(TenantReadOnlyPasswordEncryptionTask.class, ENCRYPTOR_FIELD, encryptor);
        }
    }

    @Test
    void rejectsMissingEncryptorAndUnsupportedConnectionsBeforePreparingStatements() throws Exception {
        final CustomChangeException failure = assertThrows(CustomChangeException.class, () -> validateAndExecuteWith(null));
        assertEquals("DatabasePasswordEncryptor is not initialized", failure.getMessage());
        try (Database disconnected = new MockDatabase()) {
            final CustomChangeException unsupported = assertThrows(CustomChangeException.class, () -> task.execute(disconnected));
            assertEquals("Expected Liquibase JdbcConnection but got " + MockDatabaseConnection.class.getName(), unsupported.getMessage());
            disconnected.setConnection(null);
            final CustomChangeException missing = assertThrows(CustomChangeException.class, () -> task.execute(disconnected));
            assertEquals("Expected Liquibase JdbcConnection but got null", missing.getMessage());
        }
    }

    private void deleteCommittedRows(final Long... ids) throws SQLException {
        connection.rollback();
        queries.delete(tenantServerConnections).where(tenantServerConnections.id.in(ids)).execute();
        connection.commit();
    }

    private void insert(final long id, final String password, final String hash) {
        queries.insert(tenantServerConnections).set(tenantServerConnections.id, id).set(tenantServerConnections.schemaName, "test_" + id)
                .set(tenantServerConnections.schemaPassword, "primary").set(tenantServerConnections.readonlySchemaPassword, password)
                .set(tenantServerConnections.masterPasswordHash, hash).execute();
    }

    private static Tuple row(final SQLQueryFactory factory, final long id) {
        return factory
                .select(tenantServerConnections.schemaPassword, tenantServerConnections.readonlySchemaPassword,
                        tenantServerConnections.masterPasswordHash)
                .from(tenantServerConnections).where(tenantServerConnections.id.eq(id)).fetchOne();
    }

    private String assertEncryptedAndGetHash(final SQLQueryFactory factory, final long id, final String expected) {
        final Tuple result = row(factory, id);
        assertEquals("primary", result.get(tenantServerConnections.schemaPassword));
        assertEquals(expected, encryptor.decrypt(result.get(tenantServerConnections.readonlySchemaPassword)));
        final String hash = result.get(tenantServerConnections.masterPasswordHash);
        assertTrue(encryptor.isMasterPasswordHashValid(hash));
        return hash;
    }

    private void assertUnchanged(final long id, final String password, final String hash) {
        final Tuple result = row(queries, id);
        assertEquals("primary", result.get(tenantServerConnections.schemaPassword));
        assertEquals(password, result.get(tenantServerConnections.readonlySchemaPassword));
        assertEquals(hash, result.get(tenantServerConnections.masterPasswordHash));
    }
}
