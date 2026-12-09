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
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.data.JournalEntryAssociationParametersData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.data.JournalEntrySource;
import org.apache.fineract.accounting.journalentry.exception.JournalEntriesNotFoundException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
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
    private FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    @Mock
    private PaginationHelper paginationHelper;

    private JournalEntryReadPlatformServiceImpl service;
    private JournalEntryAssociationParametersData mapperAssociations;

    @BeforeEach
    void setUp() {
        service = service(PostgreSQLTemplates.builder().build());
    }

    // getSQL() only renders the query, so the factory never needs a connection
    private JournalEntryReadPlatformServiceImpl service(final SQLTemplates templates) {
        return new JournalEntryReadPlatformServiceImpl(jdbcTemplate, glAccountReadPlatformService, officeReadPlatformService,
                financialActivityAccountRepositoryWrapper, paginationHelper,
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
        final ArgumentCaptor<String> countSqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> countArgsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), argsCaptor.capture()))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(countSqlCaptor.capture(), eq(Long.class), countArgsCaptor.capture())).thenReturn(0L);

        service.retrieveAll(SearchParameters.builder().hierarchy(HIERARCHY).build(), null, null, null, null, null, null, null, null, null,
                new JournalEntryAssociationParametersData());

        assertTrue(normalizeSql(sqlCaptor.getValue()).contains("office.hierarchy like ?"),
                "expected an office hierarchy clause when the caller's hierarchy is supplied");
        assertArrayEquals(new Object[] { HIERARCHY_PATTERN }, argsCaptor.getValue());
        assertTrue(normalizeSql(countSqlCaptor.getValue()).contains("office.hierarchy like ?"));
        assertArrayEquals(new Object[] { HIERARCHY_PATTERN }, countArgsCaptor.getValue());
    }

    @Test
    void retrieveAllWithoutHierarchyDoesNotFilterOnOfficeHierarchy() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<String> countSqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), ArgumentMatchers.<Object[]>any()))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(countSqlCaptor.capture(), eq(Long.class), ArgumentMatchers.<Object[]>any())).thenReturn(0L);

        service.retrieveAll(SearchParameters.builder().build(), null, null, null, null, null, null, null, null, null,
                new JournalEntryAssociationParametersData());

        assertFalse(sqlCaptor.getValue().contains("office.hierarchy"), "callers without a hierarchy must stay unscoped");
        assertFalse(countSqlCaptor.getValue().contains("office.hierarchy"));
    }

    @Test
    void retrieveAllWithoutAssociationsGeneratesExpectedSqlAndTotalOnPostgreSQL() {
        assertRetrieveAllBaseQuery(service);
    }

    @Test
    void retrieveAllWithoutAssociationsGeneratesExpectedSqlAndTotalOnMySQL() {
        assertRetrieveAllBaseQuery(service(MySQLTemplates.builder().build()));
    }

    private void assertRetrieveAllBaseQuery(final JournalEntryReadPlatformServiceImpl target) {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        final ArgumentCaptor<String> countSqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> countArgsCaptor = ArgumentCaptor.forClass(Object[].class);
        final JournalEntryData row = new JournalEntryData();
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), argsCaptor.capture()))
                .thenReturn(List.of(row));
        when(jdbcTemplate.queryForObject(countSqlCaptor.capture(), eq(Long.class), countArgsCaptor.capture())).thenReturn(12L);

        final Page<JournalEntryData> page = target.retrieveAll(SearchParameters.builder().limit(10).offset(20).build(), null, null, null,
                null, null, null, null, null, null, null);

        assertEquals(12, page.getTotalFilteredRecords());
        assertEquals(List.of(row), page.getPageItems());
        assertTrue(mapperAssociations != null);
        assertFalse(mapperAssociations.isRunningBalanceRequired());
        assertFalse(mapperAssociations.isTransactionDetailsRequired());

        final String sql = normalizeSql(sqlCaptor.getValue());
        final String select = sql.substring("select ".length(), sql.indexOf(" from acc_gl_journal_entry"));
        assertEquals(29, select.split(",", -1).length);
        assertBaseColumns(select);
        assertEquals(6, countJoins(sql));
        assertFalse(sql.contains("loanTransaction"));
        assertTrue(sql.endsWith("order by journalEntry.entry_date asc, journalEntry.id asc limit ? offset ?"), sql);
        assertArrayEquals(new Object[] { 10L, 20L }, argsCaptor.getValue());

        final String countSql = normalizeSql(countSqlCaptor.getValue());
        assertTrue(countSql.startsWith("select count(*) from acc_gl_journal_entry journalEntry"), countSql);
        assertEquals(6, countJoins(countSql));
        assertFalse(countSql.contains("order by"));
        assertFalse(countSql.contains("limit"));
        assertArrayEquals(new Object[] {}, countArgsCaptor.getValue());
    }

    @Test
    void retrieveAllWithAssociationsAndFiltersBindsAllPredicatesAndJoins() {
        final JournalEntryAssociationParametersData associations = new JournalEntryAssociationParametersData(true, true);
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        final ArgumentCaptor<String> countSqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> countArgsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), argsCaptor.capture()))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(countSqlCaptor.capture(), eq(Long.class), countArgsCaptor.capture())).thenReturn(0L);

        final LocalDate fromDate = LocalDate.of(2026, 1, 1);
        final LocalDate toDate = LocalDate.of(2026, 1, 31);
        final LocalDate submittedFrom = LocalDate.of(2026, 2, 1);
        final LocalDate submittedTo = LocalDate.of(2026, 2, 15);
        final SearchParameters params = SearchParameters.builder().officeId(3L).hierarchy(HIERARCHY).currencyCode("USD").loanId(77L)
                .savingsId(88L).orderBy("id").sortOrder("DESC").limit(25).build();

        service.retrieveAll(params, 9L, true, JournalEntrySource.MANUAL, fromDate, toDate, submittedFrom, submittedTo, "L77", 1,
                associations);

        final String sql = normalizeSql(sqlCaptor.getValue());
        final String select = sql.substring("select ".length(), sql.indexOf(" from acc_gl_journal_entry"));
        assertEquals(43, select.split(",", -1).length);
        assertEquals(11, countJoins(sql));
        assertFalse(sql.contains("journalEntry.entity_type_enum = ?"), "entityType must be ignored when onlyManualEntries is provided");
        assertTrue(sql.contains("journalEntry.transaction_id = ?"));
        assertTrue(sql.contains("journalEntry.office_id = ?"));
        assertTrue(sql.contains("office.hierarchy like ?"));
        assertTrue(sql.contains("journalEntry.currency_code = ?"));
        assertTrue(sql.contains("journalEntry.account_id = ?"));
        assertTrue(sql.contains("journalEntry.entry_date between ? and ?"));
        assertTrue(sql.contains("journalEntry.submitted_on_date between ? and ?"));
        assertTrue(sql.contains("journalEntry.manual_entry = ?"));
        assertTrue(sql.contains("journalEntry.loan_transaction_id in (select m_loan_transaction.id from m_loan_transaction"));
        assertTrue(sql.contains("m_loan_transaction.loan_id = ?"));
        assertTrue(sql.contains(
                "journalEntry.savings_transaction_id in (select m_savings_account_transaction.id from m_savings_account_transaction"));
        assertTrue(sql.contains("m_savings_account_transaction.savings_account_id = ?"));
        assertTrue(sql.endsWith("order by journalEntry.id desc limit ?"), sql);

        assertArrayEquals(new Object[] { "L77", 3L, HIERARCHY_PATTERN, "USD", 9L, Date.valueOf(fromDate), Date.valueOf(toDate),
                Date.valueOf(submittedFrom), Date.valueOf(submittedTo), true, true, 77L, 88L, 25L }, argsCaptor.getValue());
        assertArrayEquals(new Object[] { "L77", 3L, HIERARCHY_PATTERN, "USD", 9L, Date.valueOf(fromDate), Date.valueOf(toDate),
                Date.valueOf(submittedFrom), Date.valueOf(submittedTo), true, true, 77L, 88L }, countArgsCaptor.getValue());
        assertEquals(11, countJoins(normalizeSql(countSqlCaptor.getValue())));
        assertEquals(associations, mapperAssociations);
    }

    @Test
    void retrieveAllHandlesOpenEndedDateBoundsEntityTypeSystemSourceAndZeroLimit() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), argsCaptor.capture()))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), ArgumentMatchers.<Object[]>any())).thenReturn(4L);

        final LocalDate submittedFrom = LocalDate.of(2026, 3, 1);
        final LocalDate toDate = LocalDate.of(2026, 3, 15);
        final SearchParameters params = SearchParameters.builder().limit(0).offset(10).orderBy("transactionId").build();

        final Page<JournalEntryData> page = service.retrieveAll(params, 0L, null, JournalEntrySource.SYSTEM, null, toDate, submittedFrom,
                null, null, 1, NO_ASSOCIATIONS);

        assertEquals(4, page.getTotalFilteredRecords());
        final String sql = normalizeSql(sqlCaptor.getValue());
        assertFalse(sql.contains("journalEntry.account_id = ?"));
        assertTrue(sql.contains("journalEntry.entity_type_enum = ?"));
        assertTrue(sql.contains("journalEntry.entry_date <= ?"));
        assertTrue(sql.contains("journalEntry.submitted_on_date >= ?"));
        assertTrue(sql.contains("journalEntry.manual_entry = ?"));
        assertFalse(sql.contains("limit"));
        assertFalse(sql.contains("offset"));
        assertTrue(sql.endsWith("order by journalEntry.transaction_id asc"), sql);
        assertArrayEquals(new Object[] { 1, Date.valueOf(toDate), Date.valueOf(submittedFrom), false }, argsCaptor.getValue());
    }

    @Test
    void retrieveAllHandlesSubmittedOnDateToOnlyAndManualEntriesFalse() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), argsCaptor.capture()))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), ArgumentMatchers.<Object[]>any())).thenReturn(0L);

        final LocalDate fromDate = LocalDate.of(2026, 4, 1);
        final LocalDate submittedTo = LocalDate.of(2026, 4, 30);
        final SearchParameters params = SearchParameters.builder().orderBy("journalEntry.id").sortOrder("ASC").build();

        service.retrieveAll(params, null, false, null, fromDate, null, null, submittedTo, null, 1, NO_ASSOCIATIONS);

        final String sql = normalizeSql(sqlCaptor.getValue());
        assertFalse(sql.contains("journalEntry.entity_type_enum = ?"));
        assertFalse(sql.contains("journalEntry.manual_entry = ?"));
        assertTrue(sql.contains("journalEntry.entry_date >= ?"));
        assertTrue(sql.contains("journalEntry.submitted_on_date <= ?"));
        assertTrue(sql.endsWith("order by journalEntry.id asc"), sql);
        assertArrayEquals(new Object[] { Date.valueOf(fromDate), Date.valueOf(submittedTo) }, argsCaptor.getValue());
    }

    @Test
    void retrieveAllSupportsTransactionDetailsOrderByWhenEnabledAndRejectsWhenDisabled() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcTemplate.query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<JournalEntryData>>any(), ArgumentMatchers.<Object[]>any()))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), ArgumentMatchers.<Object[]>any())).thenReturn(0L);

        final SearchParameters params = SearchParameters.builder().orderBy("receiptNumber").sortOrder("DESC").build();
        service.retrieveAll(params, null, null, null, null, null, null, null, null, null,
                new JournalEntryAssociationParametersData(true, false));

        assertTrue(normalizeSql(sqlCaptor.getValue()).endsWith("order by paymentDetail.receipt_number desc"));

        assertThrows(InputValidationException.class,
                () -> service.retrieveAll(params, null, null, null, null, null, null, null, null, null, NO_ASSOCIATIONS));
        assertThrows(InputValidationException.class, () -> service.retrieveAll(SearchParameters.builder().orderBy("unknownColumn").build(),
                null, null, null, null, null, null, null, null, null, NO_ASSOCIATIONS));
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
