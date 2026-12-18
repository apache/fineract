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

import com.querydsl.core.QueryException;
import com.querydsl.core.Tuple;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.dml.SQLUpdateClause;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.DatabaseConnection;
import liquibase.database.core.MySQLDatabase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.SetupException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;
import org.apache.fineract.infrastructure.core.service.database.DatabasePasswordEncryptor;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TenantReadOnlyPasswordEncryptionTask implements CustomTaskChange, ApplicationContextAware {

    private static DatabasePasswordEncryptor databasePasswordEncryptor;

    @Override
    public void execute(final Database database) throws CustomChangeException {
        if (databasePasswordEncryptor == null) {
            throw new CustomChangeException("DatabasePasswordEncryptor is not initialized");
        }

        try {
            final DatabaseConnection connection = database.getConnection();

            if (!(connection instanceof JdbcConnection dbConn)) {
                throw new CustomChangeException(
                        "Expected Liquibase JdbcConnection but got " + (connection == null ? "null" : connection.getClass().getName()));
            }

            final Connection jdbcConnection = dbConn.getUnderlyingConnection();
            final Configuration configuration = new Configuration(sqlTemplates(database));
            final List<Tuple> passwords = fetchReadOnlyPasswords(database, jdbcConnection);
            final String masterPasswordHash = databasePasswordEncryptor.getMasterPasswordHash();

            for (final Tuple row : passwords) {
                final long id = row.get(tenantServerConnections.id);
                final String readOnlySchemaPassword = row.get(tenantServerConnections.readonlySchemaPassword);
                final String encryptedPassword = databasePasswordEncryptor.encrypt(readOnlySchemaPassword);

                new SQLUpdateClause(jdbcConnection, configuration, tenantServerConnections)
                        .set(tenantServerConnections.readonlySchemaPassword, encryptedPassword)
                        .set(tenantServerConnections.masterPasswordHash, masterPasswordHash)
                        .where(tenantServerConnections.id.eq(id), tenantServerConnections.readonlySchemaPassword.isNotNull(),
                                tenantServerConnections.readonlySchemaPassword.ne(""))
                        .execute();
            }
        } catch (final CustomChangeException e) {
            throw e;
        } catch (final Exception e) {
            throw encryptionFailure(e);
        }
    }

    private static CustomChangeException encryptionFailure(final Exception failure) {
        final Throwable cause = failure instanceof QueryException ? failure.getCause() : failure;
        if (cause instanceof SQLException sqlException) {
            return new CustomChangeException("Failed to encrypt tenant read-only database passwords", sqlException);
        }
        return new CustomChangeException("Unexpected error while encrypting tenant read-only database passwords", failure);
    }

    private static SQLTemplates sqlTemplates(final Database database) {
        return database instanceof MySQLDatabase ? MySQLTemplates.DEFAULT : PostgreSQLTemplates.DEFAULT;
    }

    static List<Tuple> fetchReadOnlyPasswords(final Database database, final Connection connection) {
        final SQLTemplates templates = sqlTemplates(database);
        return new SQLQuery<>(connection, templates).select(tenantServerConnections.id, tenantServerConnections.readonlySchemaPassword)
                .from(tenantServerConnections)
                .where(tenantServerConnections.readonlySchemaPassword.isNotNull(), tenantServerConnections.readonlySchemaPassword.ne(""))
                .fetch();
    }

    @Override
    public String getConfirmationMessage() {
        return "Tenant read-only database passwords encrypted";
    }

    @Override
    public void setUp() throws SetupException {
        // Not required
    }

    @Override
    public void setFileOpener(ResourceAccessor resourceAccessor) {
        // Not required
    }

    @Override
    public ValidationErrors validate(Database database) {
        ValidationErrors validationErrors = new ValidationErrors();

        if (databasePasswordEncryptor == null) {
            validationErrors.addError("DatabasePasswordEncryptor is not initialized");
        }

        return validationErrors;
    }

    @Override
    @SuppressWarnings("static-access")
    @SuppressFBWarnings("ST_WRITE_TO_STATIC_FROM_INSTANCE_METHOD")
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        TenantReadOnlyPasswordEncryptionTask.databasePasswordEncryptor = applicationContext.getBean(DatabasePasswordEncryptor.class);
    }
}
