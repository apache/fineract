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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.UncategorizedSQLException;

class JdbcTenantDetailsServiceTest {

    private final DataSource source = mock(DataSource.class);
    private final JdbcTenantDetailsService service = new JdbcTenantDetailsService(source);

    @Test
    void bindsTheIdentifierAndTranslatesStatementFailures() throws SQLException {
        final String identifier = "tenant'fixture";
        final Connection connection = mock(Connection.class);
        final PreparedStatement statement = mock(PreparedStatement.class);
        final SQLException failure = new SQLException("Statement failed", "HY000");
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenThrow(failure);

        final UncategorizedSQLException error = assertThrows(UncategorizedSQLException.class, () -> service.loadTenantById(identifier));
        assertThat(error).hasCause(failure);
        assertThat(error.getSql()).contains("left join", ".oltp_id =", ".identifier = ?").containsOnlyOnce("?")
                .doesNotContain("querydsl_tenant_store", ".report_id");
        verify(statement).setString(1, identifier);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { " ", "\t" })
    void rejectsBlankIdentifiers(final String identifier) {
        assertThatIllegalArgumentException().isThrownBy(() -> service.loadTenantById(identifier))
                .withMessage("tenantIdentifier cannot be blank");
    }
}
