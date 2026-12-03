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
package org.apache.fineract.infrastructure.bulkimport.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.infrastructure.bulkimport.data.ImportData;
import org.apache.fineract.infrastructure.bulkimport.domain.ImportDocumentRepository;
import org.apache.fineract.infrastructure.bulkimport.mapping.ImportDocumentMapper;
import org.apache.fineract.infrastructure.contentstore.util.ContentPipe;
import org.apache.fineract.infrastructure.core.service.TransactionBoundApplicationEventPublisher;
import org.apache.fineract.infrastructure.documentmanagement.service.DocumentWritePlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

class BulkImportWorkbookServiceImplGetImportsTest {

    private static final String EXPECTED_SQL = """
            select m_import_document.id, m_import_document.document_id, m_document.name, m_import_document.import_time, \
            m_import_document.end_time, m_import_document.completed, m_import_document.total_records, m_import_document.success_count, \
            m_import_document.failure_count, m_import_document.createdby_id
            from m_import_document m_import_document
            inner join m_document m_document
            on m_import_document.document_id = m_document.id
            where m_import_document.entity_type = ?
            order by m_import_document.id desc""";

    private final PlatformSecurityContext securityContext = mock(PlatformSecurityContext.class);
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private String executedSql;

    @Test
    void getImportsMapsAllFieldsOnPostgreSQL() throws SQLException {
        BulkImportWorkbookService service = service(PostgreSQLTemplates.builder().build(), fullRow());

        List<ImportData> result = new ArrayList<>(service.getImports(GlobalEntityType.OFFICES));

        assertEquals(1, result.size());
        assertFullRow(result.get(0));
        assertEquals(EXPECTED_SQL, executedSql);
        verify(securityContext).authenticatedUser();
        verify(statement).setInt(1, GlobalEntityType.OFFICES.getValue());
    }

    @Test
    void getImportsMapsAllFieldsOnMySQL() throws SQLException {
        BulkImportWorkbookService service = service(MySQLTemplates.builder().build(), fullRow());

        List<ImportData> result = new ArrayList<>(service.getImports(GlobalEntityType.OFFICES));

        assertEquals(1, result.size());
        assertFullRow(result.get(0));
        assertEquals(EXPECTED_SQL, executedSql);
        verify(securityContext).authenticatedUser();
        verify(statement).setInt(1, GlobalEntityType.OFFICES.getValue());
    }

    @Test
    void getImportsReturnsEmptyListWhenNoRows() throws SQLException {
        BulkImportWorkbookService service = service(PostgreSQLTemplates.builder().build());

        List<ImportData> result = new ArrayList<>(service.getImports(GlobalEntityType.OFFICES));

        assertTrue(result.isEmpty());
        assertEquals(EXPECTED_SQL, executedSql);
        verify(statement).setInt(1, GlobalEntityType.OFFICES.getValue());
    }

    @Test
    void getImportsHandlesNullableColumns() throws SQLException {
        Object[] row = { 5L, 12, "offices.xlsx", null, null, null, null, null, null, null };
        BulkImportWorkbookService service = service(PostgreSQLTemplates.builder().build(), row);

        List<ImportData> result = new ArrayList<>(service.getImports(GlobalEntityType.OFFICES));

        assertEquals(1, result.size());
        ImportData data = result.get(0);
        assertEquals(5L, data.getImportId());
        assertEquals(12L, data.getDocumentId());
        assertEquals("offices.xlsx", data.getName());
        assertNull(data.getImportTime());
        assertNull(data.getEndTime());
        assertFalse(data.getCompleted());
        assertNull(data.getTotalRecords());
        assertNull(data.getSuccessCount());
        assertNull(data.getFailureCount());
        assertEquals(0L, data.getCreatedBy());
    }

    private static Object[] fullRow() {
        return new Object[] { 9L, 42, "offices_jan.xlsx", Timestamp.valueOf(LocalDateTime.of(2026, 11, 20, 8, 30)),
                Timestamp.valueOf(LocalDateTime.of(2026, 11, 20, 9, 15)), true, 100L, 95L, 5L, 1L };
    }

    private static void assertFullRow(ImportData data) {
        assertEquals(9L, data.getImportId());
        assertEquals(42L, data.getDocumentId());
        assertEquals("offices_jan.xlsx", data.getName());
        assertEquals(LocalDate.of(2026, 11, 20), data.getImportTime());
        assertEquals(LocalDate.of(2026, 11, 20), data.getEndTime());
        assertTrue(data.getCompleted());
        assertEquals(100, data.getTotalRecords());
        assertEquals(95, data.getSuccessCount());
        assertEquals(5, data.getFailureCount());
        assertEquals(1L, data.getCreatedBy());
    }

    private BulkImportWorkbookService service(SQLTemplates templates, Object[]... rows) throws SQLException {
        ResultSet resultSet = resultSet(rows);
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql = invocation.getArgument(0);
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet);

        return new BulkImportWorkbookServiceImpl(mock(TransactionBoundApplicationEventPublisher.class), securityContext,
                mock(ImportDocumentRepository.class), mock(DocumentWritePlatformService.class),
                new SQLQueryFactory(new Configuration(templates), () -> connection), mock(ContentPipe.class),
                mock(ImportDocumentMapper.class));
    }

    private static ResultSet resultSet(Object[]... rows) {
        AtomicInteger current = new AtomicInteger(-1);
        AtomicInteger lastColumn = new AtomicInteger();

        Answer<Object> answer = invocation -> {
            String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };

        return mock(ResultSet.class, answer);
    }
}
