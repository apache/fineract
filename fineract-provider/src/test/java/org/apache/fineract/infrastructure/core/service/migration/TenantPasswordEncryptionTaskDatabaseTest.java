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

import static org.apache.fineract.infrastructure.core.service.migration.TenantPasswordEncryptionTask.fetchUnencryptedPasswords;
import static org.apache.fineract.query.tenantstore.QTenantServerConnections.tenantServerConnections;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.spy;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Path;
import com.querydsl.sql.ColumnMetadata;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Locale;
import java.util.Objects;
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
@SpringJUnitConfig(TenantPasswordEncryptionTaskDatabaseTest.TestConfig.class)
class TenantPasswordEncryptionTaskDatabaseTest extends DatabaseContainerTest {

    private static final String ENCRYPTOR_FIELD = "databasePasswordEncryptor";

    private final DataSource dataSource;
    private final TenantPasswordEncryptionTask task;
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
            if (Objects.equals(ReflectionTestUtils.getField(taskClass, ENCRYPTOR_FIELD), encryptor)) {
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
    void selectsAndEncryptsOnlyRowsWithNullOrEmptyMasterPasswordHash() throws Exception {
        insert(11L, "same", null);
        insert(12L, "same", "");
        insert(13L, "different", null);
        insert(14L, "untouched", "existing");
        assertSelectedIds(11L, 12L, 13L);
        task.execute(database);
        final String hash = assertEncrypted(11L, "same");
        assertEquals(hash, assertEncrypted(12L, "same"));
        assertEquals(hash, assertEncrypted(13L, "different"));
        assertUnchanged(14L, "untouched", "existing");
    }

    @Test
    void doesNotReencryptRowsOnRepeatExecution() throws Exception {
        insert(25L, "protected", "existing");
        assertSelectedIds();
        task.execute(database);
        assertUnchanged(25L, "protected", "existing");

        insert(15L, "first", null);
        assertSelectedIds(15L);
        task.execute(database);
        final Tuple first = row(queries, 15L);
        assertEncrypted(first, "first");

        assertSelectedIds();
        task.execute(database);
        assertEquals(first, row(queries, 15L));
        assertUnchanged(25L, "protected", "existing");
    }

    @Test
    void respectsDatabasePaddingRulesAndAcceptsAnEmptyPassword() throws Exception {
        insert(16L, "padded", "   ");
        insert(17L, "", null);
        final boolean ignoresTrailingSpaces = database instanceof MySQLDatabase;
        assertSelectedIds(ignoresTrailingSpaces ? new Long[] { 16L, 17L } : new Long[] { 17L });
        task.execute(database);
        assertEncrypted(17L, "");
        if (ignoresTrailingSpaces) {
            assertEncrypted(16L, "padded");
        } else {
            assertUnchanged(16L, "padded", "   ");
        }
    }

    @Test
    void usesTheLiquibaseConnectionAndLeavesCommitAndRollbackToItsOwner() throws Exception {
        insert(18L, "rollback", null);
        task.execute(database);
        assertEncrypted(18L, "rollback");
        connection.rollback();
        try (Connection other = dataSource.getConnection()) {
            assertTrue(queryFactory(other).select(tenantServerConnections.id).from(tenantServerConnections)
                    .where(tenantServerConnections.id.eq(18L)).fetch().isEmpty());
        }
        insert(19L, "commit", "");
        connection.commit();
        try {
            task.execute(database);
            connection.commit();
            try (Connection other = dataSource.getConnection()) {
                assertEncrypted(row(queryFactory(other), 19L), "commit");
            }
        } finally {
            deleteCommittedRows(19L);
        }
    }

    @Test
    void rollsBackPartialEncryptionOnEncryptorFailure() throws Exception {
        insert(20L, "one", null);
        insert(21L, "two", "");
        connection.commit();
        try {
            final DatabasePasswordEncryptor failingEncryptor = spy(encryptor);
            final IllegalStateException cause = new IllegalStateException("Simulated encryption failure");
            doCallRealMethod().doThrow(cause).when(failingEncryptor).encrypt(anyString());
            ReflectionTestUtils.setField(TenantPasswordEncryptionTask.class, ENCRYPTOR_FIELD, failingEncryptor);
            final CustomChangeException failure = assertThrows(CustomChangeException.class, () -> task.execute(database));
            assertEquals("Unexpected error while encrypting tenant database passwords", failure.getMessage());
            assertSame(cause, failure.getCause());
            assertEquals(1,
                    queries.select(tenantServerConnections.id).from(tenantServerConnections).where(tenantServerConnections.id.in(20L, 21L),
                            tenantServerConnections.masterPasswordHash.isNotNull(), tenantServerConnections.masterPasswordHash.ne(""))
                            .fetch().size());
            connection.rollback();
            assertUnchanged(20L, "one", null);
            assertUnchanged(21L, "two", "");
        } finally {
            ReflectionTestUtils.setField(TenantPasswordEncryptionTask.class, ENCRYPTOR_FIELD, encryptor);
            deleteCommittedRows(20L, 21L);
        }
    }

    @Test
    void generatesTheExpectedTenantStoreColumns() {
        assertEquals("tenant_server_connections", tenantServerConnections.getTableName());
        assertColumn(tenantServerConnections.id, "id", Types.BIGINT, false);
        assertColumn(tenantServerConnections.schemaPassword, "schema_password", Types.VARCHAR, false);
        assertColumn(tenantServerConnections.masterPasswordHash, "master_password_hash", Types.VARCHAR, true);
    }

    @Test
    void preservesTheSqlExceptionWhenTheSelectFails() throws Exception {
        try (Database failing = new MockDatabase()) {
            final Connection closed = dataSource.getConnection();
            closed.close();
            failing.setConnection(new JdbcConnection(connection) {

                @Override
                public Connection getUnderlyingConnection() {
                    return closed;
                }
            });
            final CustomChangeException failure = assertThrows(CustomChangeException.class, () -> task.execute(failing));
            assertEquals("Failed to encrypt tenant database passwords", failure.getMessage());
            assertInstanceOf(SQLException.class, failure.getCause());
        }
        assertTrue(queries.selectOne().from(tenantServerConnections).fetch().isEmpty());
    }

    @Test
    void rejectsMissingEncryptorAndUnsupportedConnectionsBeforePreparingStatements() throws Exception {
        ReflectionTestUtils.setField(TenantPasswordEncryptionTask.class, ENCRYPTOR_FIELD, null);
        try {
            assertTrue(task.validate(database).hasErrors());
            final CustomChangeException failure = assertThrows(CustomChangeException.class, () -> task.execute(database));
            assertEquals("DatabasePasswordEncryptor is not initialized", failure.getMessage());
        } finally {
            ReflectionTestUtils.setField(TenantPasswordEncryptionTask.class, ENCRYPTOR_FIELD, encryptor);
        }
        try (Database disconnected = new MockDatabase()) {
            final CustomChangeException unsupported = assertThrows(CustomChangeException.class, () -> task.execute(disconnected));
            assertEquals("Expected Liquibase JdbcConnection but got " + MockDatabaseConnection.class.getName(), unsupported.getMessage());
            disconnected.setConnection(null);
            final CustomChangeException missing = assertThrows(CustomChangeException.class, () -> task.execute(disconnected));
            assertEquals("Expected Liquibase JdbcConnection but got null", missing.getMessage());
        }
    }

    private static void assertColumn(final Path<?> path, final String name, final int jdbcType, final boolean nullable) {
        final ColumnMetadata column = tenantServerConnections.getMetadata(path);
        assertEquals(name, column.getName());
        assertEquals(jdbcType, column.getJdbcType());
        assertEquals(nullable, column.isNullable());
        if (jdbcType == Types.VARCHAR) {
            assertEquals(255, column.getSize());
        }
    }

    private void assertSelectedIds(final Long... expected) {
        assertThat(fetchUnencryptedPasswords(database, connection)).extracting(row -> row.get(tenantServerConnections.id))
                .containsExactlyInAnyOrder(expected);
    }

    private void deleteCommittedRows(final Long... ids) throws SQLException {
        connection.rollback();
        queries.delete(tenantServerConnections).where(tenantServerConnections.id.in(ids)).execute();
        connection.commit();
    }

    private void insert(final long id, final String password, final String hash) {
        queries.insert(tenantServerConnections).set(tenantServerConnections.id, id).set(tenantServerConnections.schemaName, "test_" + id)
                .set(tenantServerConnections.schemaPassword, password).set(tenantServerConnections.masterPasswordHash, hash).execute();
    }

    private static Tuple row(final SQLQueryFactory factory, final long id) {
        return factory.select(tenantServerConnections.schemaPassword, tenantServerConnections.masterPasswordHash)
                .from(tenantServerConnections).where(tenantServerConnections.id.eq(id)).fetchOne();
    }

    private String assertEncrypted(final long id, final String expected) {
        return assertEncrypted(row(queries, id), expected);
    }

    private String assertEncrypted(final Tuple result, final String expected) {
        assertTrue(expected.equals(encryptor.decrypt(result.get(tenantServerConnections.schemaPassword))));
        final String hash = result.get(tenantServerConnections.masterPasswordHash);
        assertTrue(encryptor.isMasterPasswordHashValid(hash));
        return hash;
    }

    private void assertUnchanged(final long id, final String password, final String hash) {
        final Tuple result = row(queries, id);
        assertTrue(password.equals(result.get(tenantServerConnections.schemaPassword)));
        assertTrue(Objects.equals(hash, result.get(tenantServerConnections.masterPasswordHash)));
    }
}
