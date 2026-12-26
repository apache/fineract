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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class DatatableRejectionCleanupServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;

    @Mock
    private FromJsonHelper fromJsonHelper;

    @Mock
    private DatatableUtil datatableUtil;

    @Mock
    private CommandSource command;

    @InjectMocks
    private DatatableRejectionCleanupService service;

    @ParameterizedTest
    @CsvSource({ "UPDATE,DATATABLE", "CREATE,CLIENT" })
    void ignoresUnrelatedCommands(String action, String entity) {
        when(command.getActionName()).thenReturn(action);
        when(command.getEntityName()).thenReturn(entity);

        service.cleanup(command);

        verifyNoInteractions(fromJsonHelper, datatableUtil, sqlGenerator, jdbcTemplate);
    }

    @Test
    void dropsOnlyTheEscapedTableIfItExists() {
        givenRejectedCreate("Loan Details");
        when(sqlGenerator.escape("Loan Details")).thenReturn("\"Loan Details\"");

        service.cleanup(command);

        verify(datatableUtil).validateDatatableName("Loan Details");
        verify(jdbcTemplate).execute("DROP TABLE IF EXISTS \"Loan Details\"");
    }

    @Test
    void stopsBeforeBuildingSqlWhenValidationFails() {
        givenRejectedCreate("invalid.name");

        doThrow(IllegalArgumentException.class).when(datatableUtil).validateDatatableName("invalid.name");

        assertThrows(IllegalArgumentException.class, () -> service.cleanup(command));

        verifyNoInteractions(sqlGenerator, jdbcTemplate);
    }

    private void givenRejectedCreate(String name) {
        String json = "{\"datatableName\":\"" + name + "\"}";

        when(command.getActionName()).thenReturn("CREATE");
        when(command.getEntityName()).thenReturn("DATATABLE");
        when(command.getCommandAsJson()).thenReturn(json);
        when(fromJsonHelper.parse(json)).thenReturn(JsonParser.parseString(json));
    }
}
