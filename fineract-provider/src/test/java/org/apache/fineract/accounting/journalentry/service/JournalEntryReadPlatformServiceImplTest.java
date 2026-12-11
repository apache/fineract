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
package org.apache.fineract.accounting.journalentry.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.data.JournalEntryAssociationParametersData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.exception.JournalEntriesNotFoundException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class JournalEntryReadPlatformServiceImplTest {

    private static final String HIERARCHY = ".1.7.";
    private static final String HIERARCHY_PATTERN = ".1.7.%";
    private static final long ENTRY_ID = 5L;
    private static final JournalEntryAssociationParametersData NO_ASSOCIATIONS = new JournalEntryAssociationParametersData(false, false);

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private GLAccountReadPlatformService glAccountReadPlatformService;
    @Mock
    private OfficeReadPlatformService officeReadPlatformService;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;

    private JournalEntryReadPlatformServiceImpl service;
    private JournalEntryAssociationParametersData mapperAssociations;

    @BeforeEach
    void setUp() {
        service = service(PostgreSQLTemplates.builder().build());
    }

    // getSQL() only renders the query, so the factory never needs a connection
    private JournalEntryReadPlatformServiceImpl service(final SQLTemplates templates) {
        return new JournalEntryReadPlatformServiceImpl(jdbcTemplate, glAccountReadPlatformService, officeReadPlatformService,
                columnValidator, financialActivityAccountRepositoryWrapper, paginationHelper, sqlGenerator,
                new SQLQueryFactory(new Configuration(templates), () -> null)) {

            @Override
            protected GLJournalEntryMapper getGlJournalEntryMapper(final JournalEntryAssociationParametersData associationParametersData) {
                mapperAssociations = associationParametersData;
                return super.getGlJournalEntryMapper(associationParametersData);
            }
        };
    }

    @Test
    void retrieveAllWithHierarchyLimitsToOfficeSubtree() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(paginationHelper.fetchPage(eq(jdbcTemplate), sqlCaptor.capture(), argsCaptor.capture(), any())).thenReturn(null);

        service.retrieveAll(SearchParameters.builder().hierarchy(HIERARCHY).build(), null, null, null, null, null, null, null, null, null,
                new JournalEntryAssociationParametersData());

        assertTrue(sqlCaptor.getValue().contains("office.hierarchy like ?"),
                "expected an office hierarchy clause when the caller's hierarchy is supplied");
        assertTrue(Arrays.asList(argsCaptor.getValue()).contains(HIERARCHY_PATTERN),
                "expected the hierarchy prefix to be bound as a like pattern");
    }

    @Test
    void retrieveAllWithoutHierarchyDoesNotFilterOnOfficeHierarchy() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(paginationHelper.fetchPage(eq(jdbcTemplate), sqlCaptor.capture(), any(), any())).thenReturn(null);

        service.retrieveAll(SearchParameters.builder().build(), null, null, null, null, null, null, null, null, null,
                new JournalEntryAssociationParametersData());

        assertFalse(sqlCaptor.getValue().contains("office.hierarchy"), "callers without a hierarchy must stay unscoped");
    }

    @Test
    void retrieveGLJournalEntryByIdWithoutAssociationsMatchesMapperSchemaAndBindsHierarchySecond() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> bindingsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.queryForObject(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(),
                bindingsCaptor.capture())).thenReturn(null);

        service.retrieveGLJournalEntryById(ENTRY_ID, NO_ASSOCIATIONS, HIERARCHY);

        final String sql = normalizeSql(sqlCaptor.getValue());
        final String select = sql.substring("select ".length(), sql.indexOf(" from acc_gl_journal_entry"));
        assertEquals(29, select.split(",").length);
        assertBaseColumns(select);
        assertEquals(6, countJoins(sql));
        assertTrue(sql.contains("left join acc_gl_account glAccount on glAccount.id = journalEntry.account_id"));
        assertTrue(sql.contains("left join m_office office on office.id = journalEntry.office_id"));
        assertTrue(sql.contains("left join m_appuser creatingUser on creatingUser.id = journalEntry.created_by"));
        assertTrue(sql.contains("inner join m_currency currency on currency.code = journalEntry.currency_code"));
        assertTrue(sql.contains("left join m_external_asset_owner_journal_entry_mapping ownerMapping"));
        assertTrue(sql.contains("left join m_external_asset_owner assetOwner on assetOwner.id = ownerMapping.owner_id"));
        assertFalse(sql.contains("loanTransaction"));
        assertFalse(sql.contains("savingsTransaction"));
        assertFalse(sql.contains("paymentDetail"));
        assertFalse(sql.contains("paymentType"));
        assertFalse(sql.contains("note."));
        assertFalse(select.contains("runningBalanceComputed"));
        assertFalse(select.contains("receiptNumber"));
        assertTrue(sql.endsWith("where journalEntry.id = ? and office.hierarchy like ?"));
        assertArrayEquals(new Object[] { ENTRY_ID, HIERARCHY_PATTERN }, bindingsCaptor.getValue());
        assertEquals(NO_ASSOCIATIONS, mapperAssociations);
    }

    @Test
    void retrieveGLJournalEntryByIdWithAssociationsMatchesMapperSchemaAndBindings() {
        final JournalEntryAssociationParametersData associations = new JournalEntryAssociationParametersData(true, true);
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> bindingsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.queryForObject(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(),
                bindingsCaptor.capture())).thenReturn(null);

        service.retrieveGLJournalEntryById(ENTRY_ID, associations, HIERARCHY);

        final String sql = normalizeSql(sqlCaptor.getValue());
        final String select = sql.substring("select ".length(), sql.indexOf(" from acc_gl_journal_entry"));
        assertEquals(43, select.split(",").length);
        assertBaseColumns(select);
        assertTrue(select.contains("journalEntry.is_running_balance_calculated as runningBalanceComputed"));
        assertTrue(select.contains("journalEntry.office_running_balance as officeRunningBalance"));
        assertTrue(select.contains("journalEntry.organization_running_balance as organizationRunningBalance"));
        assertTrue(select.contains("paymentDetail.check_number as checkNumber"));
        assertTrue(select.contains("paymentDetail.account_number as accountNumber"));
        assertTrue(select.contains("paymentDetail.receipt_number as receiptNumber"));
        assertTrue(select.contains("paymentType.value as paymentTypeName"));
        assertTrue(select.contains("paymentDetail.payment_type_id as paymentTypeId"));
        assertTrue(select.contains("paymentDetail.bank_number as bankNumber"));
        assertTrue(select.contains("paymentDetail.routing_code as routingCode"));
        assertTrue(select.contains("note.id as noteId"));
        assertTrue(select.contains("note.note as transactionNote"));
        assertTrue(select.contains("loanTransaction.transaction_type_enum as loanTransactionType"));
        assertTrue(select.contains("savingsTransaction.transaction_type_enum as savingsTransactionType"));
        assertTrue(sql.contains("left join m_loan_transaction loanTransaction"));
        assertTrue(sql.contains("left join m_savings_account_transaction savingsTransaction"));
        assertTrue(sql.contains("left join m_payment_detail paymentDetail"));
        assertTrue(sql.contains("left join m_payment_type paymentType"));
        assertTrue(sql.contains("left join m_note note"));
        assertEquals(11, countJoins(sql));
        assertArrayEquals(new Object[] { ENTRY_ID, HIERARCHY_PATTERN }, bindingsCaptor.getValue());
        assertEquals(associations, mapperAssociations);
    }

    @Test
    void retrieveGLJournalEntryByIdNormalizesNullAssociationsForMapper() {
        final ArgumentCaptor<Object[]> bindingsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.queryForObject(anyString(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), bindingsCaptor.capture()))
                .thenReturn(null);

        service.retrieveGLJournalEntryById(ENTRY_ID, null, null);

        assertTrue(mapperAssociations != null);
        assertFalse(mapperAssociations.isRunningBalanceRequired());
        assertFalse(mapperAssociations.isTransactionDetailsRequired());
        assertArrayEquals(new Object[] { ENTRY_ID }, bindingsCaptor.getValue());
    }

    @Test
    void retrieveGLJournalEntryByIdOutsideHierarchyIsNotFound() {
        when(jdbcTemplate.queryForObject(anyString(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), any(Object[].class)))
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThrows(JournalEntriesNotFoundException.class,
                () -> service.retrieveGLJournalEntryById(ENTRY_ID, new JournalEntryAssociationParametersData(), HIERARCHY));
    }

    @Test
    void retrieveGLJournalEntryByIdWithoutHierarchyDoesNotFilterOnOfficeHierarchy() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> bindingsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.queryForObject(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(),
                bindingsCaptor.capture())).thenReturn(null);

        service.retrieveGLJournalEntryById(ENTRY_ID, NO_ASSOCIATIONS, null);

        assertFalse(sqlCaptor.getValue().contains("office.hierarchy"));
        assertArrayEquals(new Object[] { ENTRY_ID }, bindingsCaptor.getValue());
    }

    @Test
    void retrieveJournalEntriesByEntityIdBuildsQueryOnPostgreSQL() {
        assertEntityIdQuery(service);
    }

    @Test
    void retrieveJournalEntriesByEntityIdBuildsQueryOnMySQL() {
        assertEntityIdQuery(service(MySQLTemplates.builder().build()));
    }

    @Test
    void retrieveJournalEntriesByEntityIdReturnsEmptyPageForNullArguments() {
        assertEmptyPage(service.retrieveJournalEntriesByEntityId(null, 42L, 1));
        assertEmptyPage(service.retrieveJournalEntriesByEntityId("L42", null, 1));
        assertEmptyPage(service.retrieveJournalEntriesByEntityId("L42", 42L, null));
        verify(paginationHelper, never()).fetchPage(any(), anyString(), any(), any());
    }

    @Test
    void retrieveJournalEntriesByEntityIdKeepsTheNotFoundException() {
        when(paginationHelper.fetchPage(eq(jdbcTemplate), anyString(), any(), any())).thenThrow(new EmptyResultDataAccessException(1));

        assertThrows(JournalEntriesNotFoundException.class, () -> service.retrieveJournalEntriesByEntityId("L42", 42L, 1));
    }

    private void assertEntityIdQuery(final JournalEntryReadPlatformServiceImpl target) {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        final Page<JournalEntryData> page = new Page<>(List.of(), 0);
        when(paginationHelper.fetchPage(eq(jdbcTemplate), sqlCaptor.capture(), argsCaptor.capture(),
                ArgumentMatchers.<RowMapper<JournalEntryData>>any())).thenReturn(page);

        assertEquals(page, target.retrieveJournalEntriesByEntityId("L42", 42L, 1));

        // quotes and parentheses are stripped so the check does not depend on how a dialect quotes or groups
        final String sql = sqlCaptor.getValue().replaceAll("\\s+", " ").replace("\"", "").replace("`", "").replace("(", "").replace(")", "")
                .trim();
        assertTrue(sql.startsWith("select journalEntry.id as id, glAccount.classification_enum as classification"), sql);
        assertTrue(sql.contains("from acc_gl_journal_entry journalEntry"), sql);
        assertTrue(sql.contains("inner join m_currency currency on currency.code = journalEntry.currency_code"), sql);
        assertTrue(sql.contains("left join m_payment_detail paymentDetail on paymentDetail.id = loanTransaction.payment_detail_id"
                + " or paymentDetail.id = savingsTransaction.payment_detail_id or paymentDetail.id = journalEntry.payment_details_id"),
                sql);
        assertTrue(sql.contains("left join m_note note on note.loan_transaction_id = loanTransaction.id"
                + " or note.savings_account_transaction_id = savingsTransaction.id"), sql);
        assertTrue(
                sql.endsWith("where journalEntry.transaction_id = ? and journalEntry.entity_id = ? and journalEntry.entity_type_enum = ?"),
                sql);
        assertArrayEquals(new Object[] { "L42", 42L, 1 }, argsCaptor.getValue());
    }

    private static void assertEmptyPage(final Page<JournalEntryData> page) {
        assertTrue(page.getPageItems().isEmpty());
        assertEquals(0, page.getTotalFilteredRecords());
    }

    private static String normalizeSql(final String sql) {
        return sql.replaceAll("\\s+", " ").replace("\"", "").replace("`", "").trim();
    }

    private static void assertBaseColumns(final String select) {
        for (final String alias : List.of("id", "classification", "glAccountName", "glAccountCode", "glAccountId", "officeId", "officeName",
                "referenceNumber", "manualEntry", "transactionDate", "entryType", "amount", "transactionId", "entityType", "entityId",
                "createdByUserId", "createdByUserName", "comments", "submittedOnDate", "createdDate", "reversed", "currencyCode",
                "currencyName", "currencyNameCode", "currencyDisplaySymbol", "currencyDigits", "inMultiplesOf", "externalAssetOwner")) {
            assertTrue(select.contains(" as " + alias), select);
        }
        assertTrue(select.contains("journalEntry.transaction_id"), select);
    }

    private static int countJoins(final String sql) {
        return sql.split("\\b(?:left|inner) join\\b", -1).length - 1;
    }
}
