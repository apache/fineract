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

import static java.util.Objects.requireNonNull;

import com.google.common.base.Splitter;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.accounting.common.AccountingEnumerations;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.data.GLAccountData;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.data.JournalEntryAssociationParametersData;
import org.apache.fineract.accounting.journalentry.data.JournalEntryData;
import org.apache.fineract.accounting.journalentry.data.JournalEntrySource;
import org.apache.fineract.accounting.journalentry.data.OfficeOpeningBalancesData;
import org.apache.fineract.accounting.journalentry.data.TransactionDetailData;
import org.apache.fineract.accounting.journalentry.data.TransactionTypeEnumData;
import org.apache.fineract.accounting.journalentry.exception.JournalEntriesNotFoundException;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.portfolio.account.PortfolioAccountType;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionEnumData;
import org.apache.fineract.portfolio.loanproduct.service.LoanEnumerations;
import org.apache.fineract.portfolio.note.data.NoteData;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionEnumData;
import org.apache.fineract.portfolio.savings.service.SavingsEnumerations;
import org.apache.fineract.query.QAccGlAccount;
import org.apache.fineract.query.QAccGlJournalEntry;
import org.apache.fineract.query.QMAppuser;
import org.apache.fineract.query.QMCurrency;
import org.apache.fineract.query.QMExternalAssetOwner;
import org.apache.fineract.query.QMExternalAssetOwnerJournalEntryMapping;
import org.apache.fineract.query.QMLoanTransaction;
import org.apache.fineract.query.QMNote;
import org.apache.fineract.query.QMOffice;
import org.apache.fineract.query.QMPaymentDetail;
import org.apache.fineract.query.QMPaymentType;
import org.apache.fineract.query.QMSavingsAccountTransaction;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

@RequiredArgsConstructor
@Service
@ConditionalOnMissingBean(value = JournalEntryReadPlatformService.class, ignored = JournalEntryReadPlatformServiceImpl.class)
public class JournalEntryReadPlatformServiceImpl implements JournalEntryReadPlatformService {

    private static final QAccGlJournalEntry JOURNAL_ENTRY = new QAccGlJournalEntry("journalEntry");
    private static final QAccGlAccount GL_ACCOUNT = new QAccGlAccount("glAccount");
    private static final QMOffice OFFICE = new QMOffice("office");
    private static final QMAppuser CREATING_USER = new QMAppuser("creatingUser");
    private static final QMCurrency CURRENCY = new QMCurrency("currency");
    private static final QMExternalAssetOwnerJournalEntryMapping OWNER_MAPPING = new QMExternalAssetOwnerJournalEntryMapping(
            "ownerMapping");
    private static final QMExternalAssetOwner ASSET_OWNER = new QMExternalAssetOwner("assetOwner");
    private static final QMLoanTransaction LOAN_TRANSACTION = new QMLoanTransaction("loanTransaction");
    private static final QMSavingsAccountTransaction SAVINGS_TRANSACTION = new QMSavingsAccountTransaction("savingsTransaction");
    private static final QMPaymentDetail PAYMENT_DETAIL = new QMPaymentDetail("paymentDetail");
    private static final QMPaymentType PAYMENT_TYPE = new QMPaymentType("paymentType");
    private static final QMNote NOTE = new QMNote("note");

    private static final Map<String, ComparableExpressionBase<?>> ORDER_BY_EXPRESSIONS = Map.ofEntries(Map.entry("id", JOURNAL_ENTRY.id),
            Map.entry("journalentry.id", JOURNAL_ENTRY.id), Map.entry("classification", GL_ACCOUNT.classificationEnum),
            Map.entry("classification_enum", GL_ACCOUNT.classificationEnum),
            Map.entry("glaccount.classification_enum", GL_ACCOUNT.classificationEnum), Map.entry("glaccountname", GL_ACCOUNT.name),
            Map.entry("glaccount.name", GL_ACCOUNT.name), Map.entry("glaccountcode", GL_ACCOUNT.glCode),
            Map.entry("gl_code", GL_ACCOUNT.glCode), Map.entry("glaccount.gl_code", GL_ACCOUNT.glCode),
            Map.entry("glaccountid", GL_ACCOUNT.id), Map.entry("glaccount.id", GL_ACCOUNT.id),
            Map.entry("account_id", JOURNAL_ENTRY.accountId), Map.entry("journalentry.account_id", JOURNAL_ENTRY.accountId),
            Map.entry("officeid", JOURNAL_ENTRY.officeId), Map.entry("office_id", JOURNAL_ENTRY.officeId),
            Map.entry("journalentry.office_id", JOURNAL_ENTRY.officeId), Map.entry("officename", OFFICE.name),
            Map.entry("office.name", OFFICE.name), Map.entry("referencenumber", JOURNAL_ENTRY.refNum),
            Map.entry("ref_num", JOURNAL_ENTRY.refNum), Map.entry("journalentry.ref_num", JOURNAL_ENTRY.refNum),
            Map.entry("manualentry", JOURNAL_ENTRY.manualEntry), Map.entry("manual_entry", JOURNAL_ENTRY.manualEntry),
            Map.entry("journalentry.manual_entry", JOURNAL_ENTRY.manualEntry), Map.entry("transactiondate", JOURNAL_ENTRY.entryDate),
            Map.entry("entry_date", JOURNAL_ENTRY.entryDate), Map.entry("journalentry.entry_date", JOURNAL_ENTRY.entryDate),
            Map.entry("entrytype", JOURNAL_ENTRY.typeEnum), Map.entry("type_enum", JOURNAL_ENTRY.typeEnum),
            Map.entry("journalentry.type_enum", JOURNAL_ENTRY.typeEnum), Map.entry("amount", JOURNAL_ENTRY.amount),
            Map.entry("journalentry.amount", JOURNAL_ENTRY.amount), Map.entry("transactionid", JOURNAL_ENTRY.transactionId),
            Map.entry("transaction_id", JOURNAL_ENTRY.transactionId), Map.entry("journalentry.transaction_id", JOURNAL_ENTRY.transactionId),
            Map.entry("entitytype", JOURNAL_ENTRY.entityTypeEnum), Map.entry("entity_type_enum", JOURNAL_ENTRY.entityTypeEnum),
            Map.entry("journalentry.entity_type_enum", JOURNAL_ENTRY.entityTypeEnum), Map.entry("entityid", JOURNAL_ENTRY.entityId),
            Map.entry("entity_id", JOURNAL_ENTRY.entityId), Map.entry("journalentry.entity_id", JOURNAL_ENTRY.entityId),
            Map.entry("createdbyuserid", CREATING_USER.id), Map.entry("creatinguser.id", CREATING_USER.id),
            Map.entry("created_by", JOURNAL_ENTRY.createdBy), Map.entry("journalentry.created_by", JOURNAL_ENTRY.createdBy),
            Map.entry("createdbyusername", CREATING_USER.username), Map.entry("username", CREATING_USER.username),
            Map.entry("creatinguser.username", CREATING_USER.username), Map.entry("comments", JOURNAL_ENTRY.description),
            Map.entry("description", JOURNAL_ENTRY.description), Map.entry("journalentry.description", JOURNAL_ENTRY.description),
            Map.entry("submittedondate", JOURNAL_ENTRY.submittedOnDate), Map.entry("submitted_on_date", JOURNAL_ENTRY.submittedOnDate),
            Map.entry("journalentry.submitted_on_date", JOURNAL_ENTRY.submittedOnDate),
            Map.entry("createddate", JOURNAL_ENTRY.createdOnUtc), Map.entry("created_on_utc", JOURNAL_ENTRY.createdOnUtc),
            Map.entry("journalentry.created_on_utc", JOURNAL_ENTRY.createdOnUtc), Map.entry("reversed", JOURNAL_ENTRY.reversed),
            Map.entry("journalentry.reversed", JOURNAL_ENTRY.reversed), Map.entry("currencycode", JOURNAL_ENTRY.currencyCode),
            Map.entry("currency_code", JOURNAL_ENTRY.currencyCode), Map.entry("journalentry.currency_code", JOURNAL_ENTRY.currencyCode),
            Map.entry("currencyname", CURRENCY.name), Map.entry("currency.name", CURRENCY.name), Map.entry("curr.name", CURRENCY.name),
            Map.entry("currencynamecode", CURRENCY.internationalizedNameCode),
            Map.entry("internationalized_name_code", CURRENCY.internationalizedNameCode),
            Map.entry("currency.internationalized_name_code", CURRENCY.internationalizedNameCode),
            Map.entry("curr.internationalized_name_code", CURRENCY.internationalizedNameCode),
            Map.entry("currencydisplaysymbol", CURRENCY.displaySymbol), Map.entry("display_symbol", CURRENCY.displaySymbol),
            Map.entry("currency.display_symbol", CURRENCY.displaySymbol), Map.entry("curr.display_symbol", CURRENCY.displaySymbol),
            Map.entry("currencydigits", CURRENCY.decimalPlaces), Map.entry("decimal_places", CURRENCY.decimalPlaces),
            Map.entry("currency.decimal_places", CURRENCY.decimalPlaces), Map.entry("curr.decimal_places", CURRENCY.decimalPlaces),
            Map.entry("inmultiplesof", CURRENCY.currencyMultiplesof), Map.entry("currency_multiplesof", CURRENCY.currencyMultiplesof),
            Map.entry("currency.currency_multiplesof", CURRENCY.currencyMultiplesof),
            Map.entry("curr.currency_multiplesof", CURRENCY.currencyMultiplesof), Map.entry("externalassetowner", ASSET_OWNER.externalId),
            Map.entry("external_id", ASSET_OWNER.externalId), Map.entry("assetowner.external_id", ASSET_OWNER.externalId),
            Map.entry("eao.external_id", ASSET_OWNER.externalId),
            Map.entry("runningbalancecomputed", JOURNAL_ENTRY.isRunningBalanceCalculated),
            Map.entry("is_running_balance_calculated", JOURNAL_ENTRY.isRunningBalanceCalculated),
            Map.entry("journalentry.is_running_balance_calculated", JOURNAL_ENTRY.isRunningBalanceCalculated),
            Map.entry("officerunningbalance", JOURNAL_ENTRY.officeRunningBalance),
            Map.entry("office_running_balance", JOURNAL_ENTRY.officeRunningBalance),
            Map.entry("journalentry.office_running_balance", JOURNAL_ENTRY.officeRunningBalance),
            Map.entry("organizationrunningbalance", JOURNAL_ENTRY.organizationRunningBalance),
            Map.entry("organization_running_balance", JOURNAL_ENTRY.organizationRunningBalance),
            Map.entry("journalentry.organization_running_balance", JOURNAL_ENTRY.organizationRunningBalance));

    private static final Map<String, ComparableExpressionBase<?>> TRANSACTION_DETAILS_ORDER_BY_EXPRESSIONS = Map.ofEntries(
            Map.entry("receiptnumber", PAYMENT_DETAIL.receiptNumber), Map.entry("receipt_number", PAYMENT_DETAIL.receiptNumber),
            Map.entry("paymentdetail.receipt_number", PAYMENT_DETAIL.receiptNumber),
            Map.entry("pd.receipt_number", PAYMENT_DETAIL.receiptNumber), Map.entry("checknumber", PAYMENT_DETAIL.checkNumber),
            Map.entry("check_number", PAYMENT_DETAIL.checkNumber), Map.entry("paymentdetail.check_number", PAYMENT_DETAIL.checkNumber),
            Map.entry("pd.check_number", PAYMENT_DETAIL.checkNumber), Map.entry("accountnumber", PAYMENT_DETAIL.accountNumber),
            Map.entry("account_number", PAYMENT_DETAIL.accountNumber),
            Map.entry("paymentdetail.account_number", PAYMENT_DETAIL.accountNumber),
            Map.entry("pd.account_number", PAYMENT_DETAIL.accountNumber), Map.entry("paymenttypename", PAYMENT_TYPE.value),
            Map.entry("paymenttype.value", PAYMENT_TYPE.value), Map.entry("pt.value", PAYMENT_TYPE.value),
            Map.entry("paymenttypeid", PAYMENT_DETAIL.paymentTypeId), Map.entry("payment_type_id", PAYMENT_DETAIL.paymentTypeId),
            Map.entry("paymentdetail.payment_type_id", PAYMENT_DETAIL.paymentTypeId),
            Map.entry("pd.payment_type_id", PAYMENT_DETAIL.paymentTypeId), Map.entry("banknumber", PAYMENT_DETAIL.bankNumber),
            Map.entry("bank_number", PAYMENT_DETAIL.bankNumber), Map.entry("paymentdetail.bank_number", PAYMENT_DETAIL.bankNumber),
            Map.entry("pd.bank_number", PAYMENT_DETAIL.bankNumber), Map.entry("routingcode", PAYMENT_DETAIL.routingCode),
            Map.entry("routing_code", PAYMENT_DETAIL.routingCode), Map.entry("paymentdetail.routing_code", PAYMENT_DETAIL.routingCode),
            Map.entry("pd.routing_code", PAYMENT_DETAIL.routingCode), Map.entry("noteid", NOTE.id), Map.entry("note.id", NOTE.id),
            Map.entry("transactionnote", NOTE.note), Map.entry("note.note", NOTE.note),
            Map.entry("loantransactiontype", LOAN_TRANSACTION.transactionTypeEnum),
            Map.entry("loantransaction.transaction_type_enum", LOAN_TRANSACTION.transactionTypeEnum),
            Map.entry("lt.transaction_type_enum", LOAN_TRANSACTION.transactionTypeEnum),
            Map.entry("savingstransactiontype", SAVINGS_TRANSACTION.transactionTypeEnum),
            Map.entry("savingstransaction.transaction_type_enum", SAVINGS_TRANSACTION.transactionTypeEnum),
            Map.entry("st.transaction_type_enum", SAVINGS_TRANSACTION.transactionTypeEnum));

    private final JdbcTemplate jdbcTemplate;
    private final GLAccountReadPlatformService glAccountReadPlatformService;
    private final OfficeReadPlatformService officeReadPlatformService;
    private final FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;

    private final PaginationHelper paginationHelper;
    private final SQLQueryFactory sqlQueryFactory;

    protected static class GLJournalEntryMapper implements RowMapper<JournalEntryData> {

        private final JournalEntryAssociationParametersData associationParametersData;

        protected GLJournalEntryMapper(final JournalEntryAssociationParametersData associationParametersData) {
            this.associationParametersData = Objects.requireNonNullElseGet(associationParametersData,
                    JournalEntryAssociationParametersData::new);
        }

        @Override
        public JournalEntryData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final Long officeId = rs.getLong("officeId");
            final String officeName = rs.getString("officeName");
            final String glCode = rs.getString("glAccountCode");
            final String glAccountName = rs.getString("glAccountName");
            final Long glAccountId = rs.getLong("glAccountId");
            final int accountTypeId = JdbcSupport.getInteger(rs, "classification");
            final EnumOptionData accountType = AccountingEnumerations.gLAccountType(accountTypeId);
            final LocalDate transactionDate = JdbcSupport.getLocalDate(rs, "transactionDate");
            final Boolean manualEntry = rs.getBoolean("manualEntry");
            final BigDecimal amount = rs.getBigDecimal("amount");
            final int entryTypeId = JdbcSupport.getInteger(rs, "entryType");
            final EnumOptionData entryType = AccountingEnumerations.journalEntryType(entryTypeId);
            final String transactionId = rs.getString("transactionId");
            final Integer entityTypeId = JdbcSupport.getInteger(rs, "entityType");
            EnumOptionData entityType = null;
            if (entityTypeId != null) {
                entityType = AccountingEnumerations.portfolioProductType(entityTypeId);
            }

            final Long entityId = JdbcSupport.getLong(rs, "entityId");
            final Long createdByUserId = rs.getLong("createdByUserId");
            final LocalDate submittedOnDate = JdbcSupport.getLocalDate(rs, "submittedOnDate");
            final OffsetDateTime createdDate = JdbcSupport.getOffsetDateTime(rs, "createdDate");
            final String createdByUserName = rs.getString("createdByUserName");
            final String comments = rs.getString("comments");
            final Boolean reversed = rs.getBoolean("reversed");
            final String referenceNumber = rs.getString("referenceNumber");
            BigDecimal officeRunningBalance = null;
            BigDecimal organizationRunningBalance = null;
            Boolean runningBalanceComputed = null;

            final String currencyCode = rs.getString("currencyCode");
            final String currencyName = rs.getString("currencyName");
            final String currencyNameCode = rs.getString("currencyNameCode");
            final String currencyDisplaySymbol = rs.getString("currencyDisplaySymbol");
            final Integer currencyDigits = JdbcSupport.getInteger(rs, "currencyDigits");
            final Integer inMultiplesOf = JdbcSupport.getInteger(rs, "inMultiplesOf");
            final CurrencyData currency = new CurrencyData(currencyCode, currencyName, currencyDigits, inMultiplesOf, currencyDisplaySymbol,
                    currencyNameCode);

            if (associationParametersData.isRunningBalanceRequired()) {
                officeRunningBalance = rs.getBigDecimal("officeRunningBalance");
                organizationRunningBalance = rs.getBigDecimal("organizationRunningBalance");
                runningBalanceComputed = rs.getBoolean("runningBalanceComputed");
            }
            TransactionDetailData transactionDetailData = null;

            if (associationParametersData.isTransactionDetailsRequired()) {
                PaymentDetailData paymentDetailData = null;
                final Long paymentTypeId = JdbcSupport.getLong(rs, "paymentTypeId");
                if (paymentTypeId != null) {
                    final String typeName = rs.getString("paymentTypeName");
                    final PaymentTypeData paymentType = PaymentTypeData.builder().id(paymentTypeId).name(typeName).build();
                    final String accountNumber = rs.getString("accountNumber");
                    final String checkNumber = rs.getString("checkNumber");
                    final String routingCode = rs.getString("routingCode");
                    final String receiptNumber = rs.getString("receiptNumber");
                    final String bankNumber = rs.getString("bankNumber");
                    paymentDetailData = new PaymentDetailData(id, paymentType, accountNumber, checkNumber, routingCode, receiptNumber,
                            bankNumber);
                }
                NoteData noteData = null;
                final Long noteId = JdbcSupport.getLong(rs, "noteId");
                if (noteId != null) {
                    final String note = rs.getString("transactionNote");
                    noteData = NoteData.builder().id(noteId).note(note).build();
                }
                Long transaction = null;
                if (entityType != null && transactionId != null) {
                    String numericPart = transactionId.replaceAll("[^\\d]", "");
                    if (!numericPart.isEmpty()) {
                        transaction = Long.parseLong(numericPart);
                    }
                }

                TransactionTypeEnumData transactionTypeEnumData = null;

                if (PortfolioAccountType.LOAN.equals(PortfolioAccountType.fromInt(entityTypeId))) {
                    final LoanTransactionEnumData loanTransactionType = LoanEnumerations
                            .transactionType(JdbcSupport.getInteger(rs, "loanTransactionType"));
                    transactionTypeEnumData = new TransactionTypeEnumData(loanTransactionType.getId(), loanTransactionType.getCode(),
                            loanTransactionType.getValue());
                } else if (PortfolioAccountType.SAVINGS.equals(PortfolioAccountType.fromInt(entityTypeId))) {
                    final SavingsAccountTransactionEnumData savingsTransactionType = SavingsEnumerations
                            .transactionType(JdbcSupport.getInteger(rs, "savingsTransactionType"));
                    transactionTypeEnumData = new TransactionTypeEnumData(savingsTransactionType.getId(), savingsTransactionType.getCode(),
                            savingsTransactionType.getValue());
                }

                transactionDetailData = new TransactionDetailData(transaction, paymentDetailData, noteData, transactionTypeEnumData);
            }
            final String externalAssetOwner = rs.getString("externalAssetOwner");

            return new JournalEntryData(id, officeId, officeName, glAccountName, glAccountId, glCode, accountType, transactionDate,
                    entryType, amount, transactionId, manualEntry, entityType, entityId, createdByUserId, submittedOnDate, createdDate,
                    createdByUserName, comments, reversed, referenceNumber, officeRunningBalance, organizationRunningBalance,
                    runningBalanceComputed, transactionDetailData, currency, externalAssetOwner);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<JournalEntryData> retrieveAll(final SearchParameters searchParameters, final Long glAccountId,
            final Boolean onlyManualEntries, final JournalEntrySource entrySource, final LocalDate fromDate, final LocalDate toDate,
            final LocalDate submittedOnDateFrom, final LocalDate submittedOnDateTo, final String transactionId, final Integer entityType,
            final JournalEntryAssociationParametersData associationParametersData) {
        final JournalEntryAssociationParametersData associations = Objects.requireNonNullElseGet(associationParametersData,
                JournalEntryAssociationParametersData::new);

        final BooleanBuilder where = new BooleanBuilder();
        if (StringUtils.isNotBlank(transactionId)) {
            where.and(JOURNAL_ENTRY.transactionId.eq(transactionId));
        }
        if (entityType != null && entityType != 0 && onlyManualEntries == null) {
            where.and(JOURNAL_ENTRY.entityTypeEnum.eq(entityType));
        }
        if (searchParameters.hasOfficeId()) {
            where.and(JOURNAL_ENTRY.officeId.eq(searchParameters.getOfficeId()));
        }
        if (searchParameters.hasHierarchy()) {
            where.and(OFFICE.hierarchy.like(searchParameters.getHierarchy() + "%"));
        }
        if (searchParameters.hasCurrencyCode()) {
            where.and(JOURNAL_ENTRY.currencyCode.eq(searchParameters.getCurrencyCode()));
        }
        if (glAccountId != null && glAccountId != 0) {
            where.and(JOURNAL_ENTRY.accountId.eq(glAccountId));
        }
        if (fromDate != null && toDate != null) {
            where.and(JOURNAL_ENTRY.entryDate.between(Date.valueOf(fromDate), Date.valueOf(toDate)));
        } else if (fromDate != null) {
            where.and(JOURNAL_ENTRY.entryDate.goe(Date.valueOf(fromDate)));
        } else if (toDate != null) {
            where.and(JOURNAL_ENTRY.entryDate.loe(Date.valueOf(toDate)));
        }
        if (submittedOnDateFrom != null && submittedOnDateTo != null) {
            where.and(JOURNAL_ENTRY.submittedOnDate.between(Date.valueOf(submittedOnDateFrom), Date.valueOf(submittedOnDateTo)));
        } else if (submittedOnDateFrom != null) {
            where.and(JOURNAL_ENTRY.submittedOnDate.goe(Date.valueOf(submittedOnDateFrom)));
        } else if (submittedOnDateTo != null) {
            where.and(JOURNAL_ENTRY.submittedOnDate.loe(Date.valueOf(submittedOnDateTo)));
        }
        if (Boolean.TRUE.equals(onlyManualEntries)) {
            where.and(JOURNAL_ENTRY.manualEntry.isTrue());
        }
        if (entrySource != null) {
            where.and(JOURNAL_ENTRY.manualEntry.eq(entrySource == JournalEntrySource.MANUAL));
        }
        if (searchParameters.hasLoanId()) {
            final QMLoanTransaction loanTransactionSub = QMLoanTransaction.mLoanTransaction;
            where.and(JOURNAL_ENTRY.loanTransactionId.in(SQLExpressions.select(loanTransactionSub.id).from(loanTransactionSub)
                    .where(loanTransactionSub.loanId.eq(searchParameters.getLoanId()))));
        }
        if (searchParameters.hasSavingsId()) {
            final QMSavingsAccountTransaction savingsTransactionSub = QMSavingsAccountTransaction.mSavingsAccountTransaction;
            where.and(JOURNAL_ENTRY.savingsTransactionId.in(SQLExpressions.select(savingsTransactionSub.id).from(savingsTransactionSub)
                    .where(savingsTransactionSub.savingsAccountId.eq(searchParameters.getSavingsId()))));
        }

        final List<OrderSpecifier<?>> orderSpecifiers = resolveOrderBy(searchParameters, associations);
        final SQLQuery<Tuple> query = baseJournalEntryQuery(associations).where(where)
                .orderBy(orderSpecifiers.toArray(new OrderSpecifier<?>[0]));
        if (searchParameters.hasLimit()) {
            query.limit(searchParameters.getLimit());
            if (searchParameters.hasOffset()) {
                query.offset(searchParameters.getOffset());
            }
        }

        final GLJournalEntryMapper rm = getGlJournalEntryMapper(associations);
        final SQLBindings dataBindings = query.getSQL();
        final List<JournalEntryData> items = this.jdbcTemplate.query(dataBindings.getSQL(), rm,
                dataBindings.getNullFriendlyBindings().toArray());

        final SQLBindings countBindings = applyBaseJoins(this.sqlQueryFactory.select(Wildcard.count),
                associations.isTransactionDetailsRequired()).where(where).getSQL();
        final Long total = this.jdbcTemplate.queryForObject(countBindings.getSQL(), Long.class,
                countBindings.getNullFriendlyBindings().toArray());
        return new Page<>(items, total == null ? 0 : Math.toIntExact(total));
    }

    private List<OrderSpecifier<?>> resolveOrderBy(final SearchParameters searchParameters,
            final JournalEntryAssociationParametersData associations) {
        if (!searchParameters.hasOrderBy()) {
            return List.of(JOURNAL_ENTRY.entryDate.asc(), JOURNAL_ENTRY.id.asc());
        }
        final String orderBy = searchParameters.getOrderBy();
        final boolean descending = searchParameters.hasSortOrder() && "DESC".equalsIgnoreCase(searchParameters.getSortOrder());
        final List<String> parts = Splitter.on(',').trimResults().splitToList(orderBy);
        final List<OrderSpecifier<?>> specifiers = new ArrayList<>(parts.size());
        for (int i = 0; i < parts.size(); i++) {
            final String key = parts.get(i).toLowerCase(Locale.ROOT);
            ComparableExpressionBase<?> expression = ORDER_BY_EXPRESSIONS.get(key);
            if (expression == null && associations.isTransactionDetailsRequired()) {
                expression = TRANSACTION_DETAILS_ORDER_BY_EXPRESSIONS.get(key);
            }
            if (expression == null) {
                throw new InputValidationException("orderBy column '" + parts.get(i) + "' is not supported");
            }
            final boolean useDesc = descending && i == parts.size() - 1;
            specifiers.add(useDesc ? expression.desc() : expression.asc());
        }
        return specifiers;
    }

    private SQLQuery<Tuple> baseJournalEntryQuery(final JournalEntryAssociationParametersData associations) {
        final List<Expression<?>> columns = new ArrayList<>();
        columns.add(JOURNAL_ENTRY.id.as("id"));
        columns.add(GL_ACCOUNT.classificationEnum.as("classification"));
        columns.add(JOURNAL_ENTRY.transactionId);
        columns.add(GL_ACCOUNT.name.as("glAccountName"));
        columns.add(GL_ACCOUNT.glCode.as("glAccountCode"));
        columns.add(GL_ACCOUNT.id.as("glAccountId"));
        columns.add(JOURNAL_ENTRY.officeId.as("officeId"));
        columns.add(OFFICE.name.as("officeName"));
        columns.add(JOURNAL_ENTRY.refNum.as("referenceNumber"));
        columns.add(JOURNAL_ENTRY.manualEntry.as("manualEntry"));
        columns.add(JOURNAL_ENTRY.entryDate.as("transactionDate"));
        columns.add(JOURNAL_ENTRY.typeEnum.as("entryType"));
        columns.add(JOURNAL_ENTRY.amount.as("amount"));
        columns.add(JOURNAL_ENTRY.transactionId.as("transactionId"));
        columns.add(JOURNAL_ENTRY.entityTypeEnum.as("entityType"));
        columns.add(JOURNAL_ENTRY.entityId.as("entityId"));
        columns.add(CREATING_USER.id.as("createdByUserId"));
        columns.add(CREATING_USER.username.as("createdByUserName"));
        columns.add(JOURNAL_ENTRY.description.as("comments"));
        columns.add(JOURNAL_ENTRY.submittedOnDate.as("submittedOnDate"));
        columns.add(JOURNAL_ENTRY.createdOnUtc.as("createdDate"));
        columns.add(JOURNAL_ENTRY.reversed.as("reversed"));
        columns.add(JOURNAL_ENTRY.currencyCode.as("currencyCode"));
        columns.add(CURRENCY.name.as("currencyName"));
        columns.add(CURRENCY.internationalizedNameCode.as("currencyNameCode"));
        columns.add(CURRENCY.displaySymbol.as("currencyDisplaySymbol"));
        columns.add(CURRENCY.decimalPlaces.as("currencyDigits"));
        columns.add(CURRENCY.currencyMultiplesof.as("inMultiplesOf"));
        columns.add(ASSET_OWNER.externalId.as("externalAssetOwner"));

        if (associations.isRunningBalanceRequired()) {
            columns.add(JOURNAL_ENTRY.isRunningBalanceCalculated.as("runningBalanceComputed"));
            columns.add(JOURNAL_ENTRY.officeRunningBalance.as("officeRunningBalance"));
            columns.add(JOURNAL_ENTRY.organizationRunningBalance.as("organizationRunningBalance"));
        }
        if (associations.isTransactionDetailsRequired()) {
            columns.add(PAYMENT_DETAIL.receiptNumber.as("receiptNumber"));
            columns.add(PAYMENT_DETAIL.checkNumber.as("checkNumber"));
            columns.add(PAYMENT_DETAIL.accountNumber.as("accountNumber"));
            columns.add(PAYMENT_TYPE.value.as("paymentTypeName"));
            columns.add(PAYMENT_DETAIL.paymentTypeId.as("paymentTypeId"));
            columns.add(PAYMENT_DETAIL.bankNumber.as("bankNumber"));
            columns.add(PAYMENT_DETAIL.routingCode.as("routingCode"));
            columns.add(NOTE.id.as("noteId"));
            columns.add(NOTE.note.as("transactionNote"));
            columns.add(LOAN_TRANSACTION.transactionTypeEnum.as("loanTransactionType"));
            columns.add(SAVINGS_TRANSACTION.transactionTypeEnum.as("savingsTransactionType"));
        }

        return applyBaseJoins(this.sqlQueryFactory.select(columns.toArray(new Expression<?>[0])),
                associations.isTransactionDetailsRequired());
    }

    private <T> SQLQuery<T> applyBaseJoins(final SQLQuery<T> query, final boolean includeTransactionDetails) {
        query.from(JOURNAL_ENTRY).leftJoin(GL_ACCOUNT).on(GL_ACCOUNT.id.eq(JOURNAL_ENTRY.accountId)).leftJoin(OFFICE)
                .on(OFFICE.id.eq(JOURNAL_ENTRY.officeId)).leftJoin(CREATING_USER).on(CREATING_USER.id.eq(JOURNAL_ENTRY.createdBy))
                .innerJoin(CURRENCY).on(CURRENCY.code.eq(JOURNAL_ENTRY.currencyCode)).leftJoin(OWNER_MAPPING)
                .on(OWNER_MAPPING.journalEntryId.eq(JOURNAL_ENTRY.id)).leftJoin(ASSET_OWNER).on(ASSET_OWNER.id.eq(OWNER_MAPPING.ownerId));
        if (includeTransactionDetails) {
            query.leftJoin(LOAN_TRANSACTION).on(LOAN_TRANSACTION.id.eq(JOURNAL_ENTRY.loanTransactionId)).leftJoin(SAVINGS_TRANSACTION)
                    .on(SAVINGS_TRANSACTION.id.eq(JOURNAL_ENTRY.savingsTransactionId)).leftJoin(PAYMENT_DETAIL)
                    .on(PAYMENT_DETAIL.id.eq(LOAN_TRANSACTION.paymentDetailId).or(PAYMENT_DETAIL.id.eq(SAVINGS_TRANSACTION.paymentDetailId))
                            .or(PAYMENT_DETAIL.id.eq(JOURNAL_ENTRY.paymentDetailsId)))
                    .leftJoin(PAYMENT_TYPE).on(PAYMENT_TYPE.id.eq(PAYMENT_DETAIL.paymentTypeId)).leftJoin(NOTE)
                    .on(NOTE.loanTransactionId.eq(LOAN_TRANSACTION.id).or(NOTE.savingsAccountTransactionId.eq(SAVINGS_TRANSACTION.id)));
        }
        return query;
    }

    protected GLJournalEntryMapper getGlJournalEntryMapper(JournalEntryAssociationParametersData associationParametersData) {
        return new GLJournalEntryMapper(associationParametersData);
    }

    @Override
    @Transactional(readOnly = true)
    public JournalEntryData retrieveGLJournalEntryById(final long glJournalEntryId,
            final JournalEntryAssociationParametersData associationParametersData, final String officeHierarchy) {
        final JournalEntryAssociationParametersData associations = Objects.requireNonNullElseGet(associationParametersData,
                JournalEntryAssociationParametersData::new);

        final BooleanBuilder where = new BooleanBuilder(JOURNAL_ENTRY.id.eq(glJournalEntryId));
        if (StringUtils.isNotBlank(officeHierarchy)) {
            where.and(OFFICE.hierarchy.like(officeHierarchy + "%"));
        }

        final SQLBindings bindings = baseJournalEntryQuery(associations).where(where).getSQL();
        try {
            final GLJournalEntryMapper rm = getGlJournalEntryMapper(associations);
            return this.jdbcTemplate.queryForObject(bindings.getSQL(), rm, bindings.getNullFriendlyBindings().toArray());
        } catch (final EmptyResultDataAccessException e) {
            throw new JournalEntriesNotFoundException(glJournalEntryId, e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public OfficeOpeningBalancesData retrieveOfficeOpeningBalances(final Long officeId, String currencyCode) {

        final FinancialActivityAccount financialActivityAccountId = this.financialActivityAccountRepositoryWrapper
                .findByFinancialActivityTypeWithNotFoundDetection(300);
        final Long contraId = financialActivityAccountId.getGlAccount().getId();
        if (contraId == null) {
            throw new GeneralPlatformDomainRuleException(
                    "error.msg.financial.activity.mapping.opening.balance.contra.account.cannot.be.null",
                    "office-opening-balances-contra-account value can not be null", "office-opening-balances-contra-account");
        }

        final JournalEntryAssociationParametersData associationParametersData = new JournalEntryAssociationParametersData();
        final GLAccountData contraAccount = this.glAccountReadPlatformService.retrieveGLAccountById(contraId, associationParametersData);
        if (!GLAccountType.fromInt(requireNonNull(requireNonNull(contraAccount.getType()).getId()).intValue()).isEquityType()) {
            throw new GeneralPlatformDomainRuleException(
                    "error.msg.configuration.opening.balance.contra.account.value.is.invalid.account.type",
                    "Global configuration 'office-opening-balances-contra-account' value is not an equity type account", contraId);
        }

        final OfficeData officeData = this.officeReadPlatformService.retrieveOffice(officeId);
        final List<JournalEntryData> allOpeningTransactions = populateAllTransactionsFromGLAccounts(contraId);
        final String contraTransactionId = retrieveContraAccountTransactionId(officeId, contraId, currencyCode);

        List<JournalEntryData> existingOpeningBalanceTransactions = new ArrayList<>();
        if (StringUtils.isNotBlank(contraTransactionId)) {
            existingOpeningBalanceTransactions = retrieveOfficeBalanceTransactions(officeId, contraTransactionId, currencyCode);
        }
        final List<JournalEntryData> transactions = populateOpeningBalances(existingOpeningBalanceTransactions, allOpeningTransactions);
        final List<JournalEntryData> assetAccountOpeningBalances = new ArrayList<>();
        final List<JournalEntryData> liabilityAccountOpeningBalances = new ArrayList<>();
        final List<JournalEntryData> incomeAccountOpeningBalances = new ArrayList<>();
        final List<JournalEntryData> equityAccountOpeningBalances = new ArrayList<>();
        final List<JournalEntryData> expenseAccountOpeningBalances = new ArrayList<>();

        for (final JournalEntryData journalEntryData : transactions) {
            final GLAccountType type = GLAccountType.fromInt(journalEntryData.getGlAccountType().getId().intValue());
            if (type.isAssetType()) {
                assetAccountOpeningBalances.add(journalEntryData);
            } else if (type.isLiabilityType()) {
                liabilityAccountOpeningBalances.add(journalEntryData);
            } else if (type.isEquityType()) {
                equityAccountOpeningBalances.add(journalEntryData);
            } else if (type.isIncomeType()) {
                incomeAccountOpeningBalances.add(journalEntryData);
            } else if (type.isExpenseType()) {
                expenseAccountOpeningBalances.add(journalEntryData);
            }
        }

        final LocalDate transactionDate = DateUtils.getBusinessLocalDate();

        return OfficeOpeningBalancesData.createNew(officeId, officeData.getName(), transactionDate, contraAccount,
                assetAccountOpeningBalances, liabilityAccountOpeningBalances, incomeAccountOpeningBalances, equityAccountOpeningBalances,
                expenseAccountOpeningBalances);
    }

    private List<JournalEntryData> populateOpeningBalances(final List<JournalEntryData> existingOpeningBalanceTransactions,
            final List<JournalEntryData> allOpeningTransactions) {
        final List<JournalEntryData> allOpeningBalanceTransactions = new ArrayList<>(allOpeningTransactions.size());
        for (final JournalEntryData newOpeningBalanceTransaction : allOpeningTransactions) {
            boolean isNewTransactionAddedToCollection = false;
            for (final JournalEntryData existingOpeningBalanceTransaction : existingOpeningBalanceTransactions) {
                if (newOpeningBalanceTransaction.getGlAccountId().equals(existingOpeningBalanceTransaction.getGlAccountId())) {
                    allOpeningBalanceTransactions.add(existingOpeningBalanceTransaction);
                    isNewTransactionAddedToCollection = true;
                    break;
                }
            }
            if (!isNewTransactionAddedToCollection) {
                allOpeningBalanceTransactions.add(newOpeningBalanceTransaction);
            }
        }
        return allOpeningBalanceTransactions;
    }

    private List<JournalEntryData> populateAllTransactionsFromGLAccounts(final Long contraId) {
        final List<GLAccountData> glAccounts = this.glAccountReadPlatformService.retrieveAllEnabledDetailGLAccounts();
        final List<JournalEntryData> openingBalanceTransactions = new ArrayList<>(glAccounts.size());

        for (final GLAccountData glAccountData : glAccounts) {
            if (!contraId.equals(glAccountData.getId())) {
                final JournalEntryData openingBalanceTransaction = JournalEntryData.fromGLAccountData(glAccountData);
                openingBalanceTransactions.add(openingBalanceTransaction);
            }
        }
        return openingBalanceTransactions;
    }

    private List<JournalEntryData> retrieveOfficeBalanceTransactions(final Long officeId, final String transactionId,
            final String currencyCode) {
        final Long contraId = null;
        return retrieveContraTransactions(officeId, contraId, transactionId, currencyCode).getPageItems();
    }

    private String retrieveContraAccountTransactionId(final Long officeId, final Long contraId, final String currencyCode) {
        final String transactionId = "";
        final Page<JournalEntryData> contraJournalEntries = retrieveContraTransactions(officeId, contraId, transactionId, currencyCode);
        if (!CollectionUtils.isEmpty(contraJournalEntries.getPageItems())) {
            final JournalEntryData contraTransaction = contraJournalEntries.getPageItems()
                    .get(contraJournalEntries.getPageItems().size() - 1);
            return contraTransaction.getTransactionId();
        }
        return transactionId;
    }

    private Page<JournalEntryData> retrieveContraTransactions(final Long officeId, final Long contraId, final String transactionId,
            final String currencyCode) {
        final Integer entityType = null;
        final Boolean onlyManualEntries = null;
        final LocalDate fromDate = null;
        final LocalDate toDate = null;
        final LocalDate submittedOnDateFrom = null;
        final LocalDate submittedOnDateTo = null;
        final JournalEntryAssociationParametersData associationParametersData = null;

        final SearchParameters searchParameters = SearchParameters.builder().orphansOnly(false).officeId(officeId).offset(0)
                .orderBy("journalEntry.id").sortOrder("ASC").currencyCode(currencyCode).build();

        return retrieveAll(searchParameters, contraId, onlyManualEntries, null, fromDate, toDate, submittedOnDateFrom, submittedOnDateTo,
                transactionId, entityType, associationParametersData);

    }

    @Override
    @Transactional(readOnly = true)
    public Page<JournalEntryData> retrieveJournalEntriesByEntityId(final String transactionId, final Long entityId,
            final Integer entityType) {
        // QueryDSL does not accept null values in eq(); the native query never matched a row for a null filter either
        if (transactionId == null || entityId == null || entityType == null) {
            return new Page<>(List.of(), 0);
        }

        final JournalEntryAssociationParametersData associationParametersData = new JournalEntryAssociationParametersData(true, true);
        try {
            // The rows are read through the mapper returned by getGlJournalEntryMapper and counted by PaginationHelper.
            final GLJournalEntryMapper rm = getGlJournalEntryMapper(associationParametersData);
            final SQLBindings query = baseJournalEntryQuery(associationParametersData).where(JOURNAL_ENTRY.transactionId.eq(transactionId),
                    JOURNAL_ENTRY.entityId.eq(entityId), JOURNAL_ENTRY.entityTypeEnum.eq(entityType)).getSQL();
            return this.paginationHelper.fetchPage(this.jdbcTemplate, query.getSQL(), query.getNullFriendlyBindings().toArray(), rm);
        } catch (final EmptyResultDataAccessException e) {
            throw new JournalEntriesNotFoundException(entityId, e);
        }
    }
}
