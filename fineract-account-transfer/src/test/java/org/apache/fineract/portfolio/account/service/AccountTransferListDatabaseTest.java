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
package org.apache.fineract.portfolio.account.service;

import static org.apache.fineract.query.QMAccountTransferDetails.mAccountTransferDetails;
import static org.apache.fineract.query.QMAccountTransferTransaction.mAccountTransferTransaction;
import static org.apache.fineract.query.QMClient.mClient;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.apache.fineract.query.QMPaymentDetail.mPaymentDetail;
import static org.apache.fineract.query.QMPaymentType.mPaymentType;
import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.exception.SqlValidationException;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.infrastructure.security.utils.DefaultSqlValidator;
import org.apache.fineract.infrastructure.security.utils.TableColumnReader;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.portfolio.account.data.AccountTransferData;
import org.apache.fineract.portfolio.account.mapper.AccountTransfersMapper;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestInstance(Lifecycle.PER_CLASS)
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ AccountTransfersReadPlatformServiceImpl.class, AccountTransfersMapper.class, PaginationHelper.class, DatabaseTypeResolver.class,
        AccountTransferListDatabaseTest.TestConfig.class, ColumnValidator.class, DefaultSqlValidator.class })
@MockitoBean(types = { ClientReadPlatformService.class, OfficeReadPlatformService.class, PortfolioAccountReadPlatformService.class,
        TableColumnReader.class })
@TestPropertySource(properties = { "fineract.sql-validation.patterns[0].name=blocked",
        "fineract.sql-validation.patterns[0].pattern=blocked", "fineract.sql-validation.profiles[0].name=main",
        "fineract.sql-validation.profiles[0].pattern-refs[0].name=blocked", "fineract.sql-validation.profiles[0].pattern-refs[0].order=0",
        "fineract.sql-validation.patterns[1].name=columnRule", "fineract.sql-validation.patterns[1].pattern=transferDescription|asc",
        "fineract.sql-validation.profiles[1].name=column", "fineract.sql-validation.profiles[1].pattern-refs[0].name=columnRule",
        "fineract.sql-validation.profiles[1].pattern-refs[0].order=0" })
class AccountTransferListDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate DATE = LocalDate.of(2026, 4, 3);
    private static final Timestamp CREATED = Timestamp.valueOf(DATE.atStartOfDay());
    private static final long FROM_OFFICE = 8111L;
    private static final long TO_OFFICE = 8112L;
    private static final long FROM_CLIENT = 8121L;
    private static final long TO_CLIENT = 8122L;
    private static final long SAVINGS = 8131L;
    private static final long OTHER_SAVINGS = 8132L;
    private static final long LOAN = 8141L;
    private static final long PAYMENT = 8151L;
    private static final int PAYMENT_TYPE = 8152;
    private static final long SAVINGS_TO_LOAN = 8161L;
    private static final long LOAN_TO_SAVINGS = 8162L;
    private static final long NO_CLIENT = 8163L;
    private static final long SAVINGS_TO_SAVINGS = 8164L;

    private final SQLQueryFactory queryFactory;
    private final AccountTransfersReadPlatformService service;
    private final PlatformTransactionManager transactionManager;
    private final DatabaseTypeResolver databaseType;

    @BeforeAll
    void createTransfers() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertClient(FROM_OFFICE, FROM_CLIENT, "North", "Alice");
            insertClient(TO_OFFICE, TO_CLIENT, "South", "Bob");
            insertSavings(SAVINGS, "source");
            insertSavings(OTHER_SAVINGS, "destination");
            insertLoan();
            queryFactory.insert(mPaymentType).set(mPaymentType.id, PAYMENT_TYPE).set(mPaymentType.value, "Voucher")
                    .set(mPaymentType.isSystemDefined, false).set(mPaymentType.orderPosition, 1).execute();
            queryFactory.insert(mPaymentDetail).set(mPaymentDetail.id, PAYMENT).set(mPaymentDetail.paymentTypeId, PAYMENT_TYPE)
                    .set(mPaymentDetail.accountNumber, "A1").set(mPaymentDetail.checkNumber, "C2").set(mPaymentDetail.routingCode, "R3")
                    .set(mPaymentDetail.receiptNumber, "P4").set(mPaymentDetail.bankNumber, "B5").execute();
            insertDetails(SAVINGS_TO_LOAN, TO_CLIENT, SAVINGS, null, null, LOAN);
            insertDetails(LOAN_TO_SAVINGS, TO_CLIENT, null, LOAN, OTHER_SAVINGS, null);
            insertDetails(NO_CLIENT, null, SAVINGS, null, OTHER_SAVINGS, null);
            insertDetails(SAVINGS_TO_SAVINGS, TO_CLIENT, SAVINGS, null, OTHER_SAVINGS, null);
            queryFactory.update(mAccountTransferDetails).set(mAccountTransferDetails.fromOfficeId, TO_OFFICE)
                    .set(mAccountTransferDetails.toOfficeId, FROM_OFFICE).where(mAccountTransferDetails.id.eq(LOAN_TO_SAVINGS)).execute();
            queryFactory.update(mAccountTransferDetails).set(mAccountTransferDetails.fromClientId, TO_CLIENT)
                    .set(mAccountTransferDetails.toClientId, FROM_CLIENT).where(mAccountTransferDetails.id.eq(SAVINGS_TO_SAVINGS))
                    .execute();
            insertTransfer(8201L, SAVINGS_TO_LOAN, DATE, "31.234567", true);
            insertTransfer(8202L, SAVINGS_TO_LOAN, DATE, "10", false);
            insertTransfer(8203L, LOAN_TO_SAVINGS, DATE.plusDays(1), "21", false);
            insertTransfer(8204L, NO_CLIENT, DATE, "50", false);
            insertTransfer(8205L, SAVINGS_TO_SAVINGS, DATE.plusDays(2), "40", false);
            queryFactory.update(mAccountTransferTransaction).set(mAccountTransferTransaction.currencyCode, "KWD")
                    .set(mAccountTransferTransaction.currencyDigits, 3).where(mAccountTransferTransaction.id.eq(8203L)).execute();
            queryFactory.update(mAccountTransferTransaction).set(mAccountTransferTransaction.paymentDetailId, PAYMENT)
                    .set(mAccountTransferTransaction.transactionTime,
                            Expressions.timeTemplate(Time.class, "cast({0} as time(6))", "09:12:13.123456"))
                    .set(mAccountTransferTransaction.transactionTimeOffset, -12600).set(mAccountTransferTransaction.currencyMultiplesof, 5)
                    .where(mAccountTransferTransaction.id.eq(8201L)).execute();
            if (databaseType.isMySQL()) {
                assertThat(queryFactory
                        .select(Expressions.numberTemplate(Integer.class, "microsecond({0})", mAccountTransferTransaction.transactionTime))
                        .from(mAccountTransferTransaction).where(mAccountTransferTransaction.id.eq(8201L)).fetchOne()).isZero();
            }
        });
    }

    @AfterAll
    void removeTransfers() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mAccountTransferTransaction).where(mAccountTransferTransaction.id.in(8201L, 8202L, 8203L, 8204L, 8205L))
                    .execute();
            queryFactory.delete(mAccountTransferDetails)
                    .where(mAccountTransferDetails.id.in(SAVINGS_TO_LOAN, LOAN_TO_SAVINGS, NO_CLIENT, SAVINGS_TO_SAVINGS)).execute();
            queryFactory.delete(mPaymentDetail).where(mPaymentDetail.id.eq(PAYMENT)).execute();
            queryFactory.delete(mPaymentType).where(mPaymentType.id.eq(PAYMENT_TYPE)).execute();
            queryFactory.delete(mLoan).where(mLoan.id.eq(LOAN)).execute();
            queryFactory.delete(mSavingsAccount).where(mSavingsAccount.id.in(SAVINGS, OTHER_SAVINGS)).execute();
            queryFactory.delete(mClient).where(mClient.id.in(FROM_CLIENT, TO_CLIENT)).execute();
            queryFactory.delete(mOffice).where(mOffice.id.in(FROM_OFFICE, TO_OFFICE)).execute();
        });
    }

    @Test
    void mapsReversedTransferAndOptionalPaymentOnAStandaloneRead() {
        final Page<AccountTransferData> result = service.retrieveAll(SearchParameters.builder().orderBy("id").build(), SAVINGS_TO_LOAN);
        assertThat(result.getTotalFilteredRecords()).isEqualTo(2);
        assertThat(result.getPageItems()).extracting(AccountTransferData::getId).containsExactly(8201L, 8202L);
        final AccountTransferData transfer = result.getPageItems().getFirst();
        assertThat(transfer.getReversed()).isTrue();
        assertThat(transfer.getTransferDate()).isEqualTo(DATE);
        final OffsetTime expectedTime = OffsetTime.parse(databaseType.isMySQL() ? "09:12:13-03:30" : "09:12:13.123456-03:30");
        assertThat(transfer.getTransferTime()).isEqualTo(expectedTime);
        assertThat(transfer.getTransferAmount()).isEqualTo(new BigDecimal("31.234567"));
        assertThat(transfer.getTransferDescription()).isEqualTo("Transfer 8201");
        assertThat(transfer.getCurrency().getCode()).isEqualTo("USD");
        assertThat(transfer.getCurrency().getName()).isEqualTo("US Dollar");
        assertThat(transfer.getCurrency().getNameCode()).isEqualTo("currency.USD");
        assertThat(transfer.getCurrency().getDisplaySymbol()).isEqualTo("$");
        assertThat(transfer.getCurrency().getDecimalPlaces()).isEqualTo(2);
        assertThat(transfer.getCurrency().getInMultiplesOf()).isEqualTo(5);
        assertThat(transfer.getFromOffice().getId()).isEqualTo(FROM_OFFICE);
        assertThat(transfer.getToOffice().getId()).isEqualTo(TO_OFFICE);
        assertThat(transfer.getFromClient().getDisplayName()).isEqualTo("Alice");
        assertThat(transfer.getToClient().getDisplayName()).isEqualTo("Bob");
        assertThat(transfer.getFromClient().getOfficeName()).isEqualTo("North");
        assertThat(transfer.getToClient().getOfficeName()).isEqualTo("South");
        assertThat(transfer.getFromAccount().getAccountNo()).isEqualTo("source");
        assertThat(transfer.getFromAccountType().getId()).isEqualTo(2L);
        assertThat(transfer.getToAccount().getAccountNo()).isEqualTo("loan");
        assertThat(transfer.getToAccountType().getId()).isEqualTo(1L);
        final PaymentDetailData payment = transfer.getPaymentDetailData();
        assertThat(payment.getId()).isEqualTo(PAYMENT);
        assertThat(payment.getPaymentType().getId()).isEqualTo((long) PAYMENT_TYPE);
        assertThat(payment.getPaymentType().getName()).isEqualTo("Voucher");
        assertThat(payment.getAccountNumber()).isEqualTo("A1");
        assertThat(payment.getCheckNumber()).isEqualTo("C2");
        assertThat(payment.getRoutingCode()).isEqualTo("R3");
        assertThat(payment.getReceiptNumber()).isEqualTo("P4");
        assertThat(payment.getBankNumber()).isEqualTo("B5");
        final AccountTransferData other = result.getPageItems().getLast();
        assertThat(other.getReversed()).isFalse();
        assertThat(other.getTransferTime()).isNull();
        assertThat(other.getPaymentDetailData()).isNull();
        assertThat(other.getCurrency().getInMultiplesOf()).isNull();
    }

    @Test
    void mapsLoanAndSavingsSourcesToTheDestinationSavingsAccount() {
        final Page<AccountTransferData> result = service.retrieveAll(SearchParameters.builder().orderBy("id").offset(2).limit(2).build(),
                null);
        assertThat(result.getPageItems()).extracting(AccountTransferData::getId).containsExactly(8203L, 8205L);
        assertThat(result.getPageItems()).extracting(item -> item.getFromAccount().getId()).containsExactly(LOAN, SAVINGS);
        assertThat(result.getPageItems()).extracting(item -> item.getFromAccountType().getId()).containsExactly(1L, 2L);
        assertThat(result.getPageItems()).allSatisfy(item -> {
            assertThat(item.getToAccount().getId()).isEqualTo(OTHER_SAVINGS);
            assertThat(item.getToAccount().getAccountNo()).isEqualTo("destination");
            assertThat(item.getToAccountType().getId()).isEqualTo(2L);
        });
        assertThat(result.getTotalFilteredRecords()).isEqualTo(4);
    }

    @ParameterizedTest
    @CsvSource({ "transferAmount,desc,8205,8201,8203,8202", "att.AMOUNT,ASC,8202,8203,8201,8205", "ATT.amount,,8202,8203,8201,8205",
            "' transferDate, id ',dEsC,8202,8201,8203,8205", "TrAnsFerAmount,,8202,8203,8201,8205", "'isReversed, id',,8202,8203,8205,8201",
            "'currencyCode, id',,8203,8201,8202,8205", "'currencyDigits, id',,8201,8202,8205,8203",
            "'fromOfficeName, id',,8201,8202,8205,8203", "'toOfficeName, id',,8203,8201,8202,8205",
            "'fromclient.display_name, id',DESC,8203,8202,8201,8205", "'toClientName, id',,8205,8201,8202,8203" })
    void ordersByAliasesAndQualifiedColumns(final String orderBy, final String direction, final long first, final long second,
            final long third, final long fourth) {
        final SearchParameters parameters = SearchParameters.builder().orderBy(orderBy).sortOrder(direction).build();
        assertThat(service.retrieveAll(parameters, null).getPageItems()).extracting(AccountTransferData::getId).containsExactly(first,
                second, third, fourth);
    }

    @ParameterizedTest
    @CsvSource({ "transferTime,8202,8201", "transferTimeOffset,8201,8202" })
    void distinguishesLocalTimeFromItsOffset(final String key, final long first, final long second) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            queryFactory.update(mAccountTransferTransaction).set(mAccountTransferTransaction.transactionTime, Time.valueOf("08:00:00"))
                    .set(mAccountTransferTransaction.transactionTimeOffset, 3600).where(mAccountTransferTransaction.id.eq(8202L)).execute();
            final SearchParameters search = SearchParameters.builder().orderBy(key).build();
            assertThat(service.retrieveAll(search, SAVINGS_TO_LOAN).getPageItems()).extracting(AccountTransferData::getId)
                    .containsExactly(first, second);
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0, -1 })
    void ignoresOffsetWithoutPositiveLimitAndDoesNotFilterByExternalId(final Integer limit) {
        final SearchParameters search = SearchParameters.builder().externalId("unrelated").orderBy(" ").sortOrder("DESC").offset(3)
                .limit(limit).build();
        final Page<AccountTransferData> result = service.retrieveAll(search, null);
        assertThat(result.getPageItems()).extracting(AccountTransferData::getId).containsExactlyInAnyOrder(8201L, 8202L, 8203L, 8205L);
        assertThat(result.getTotalFilteredRecords()).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(longs = { NO_CLIENT, 8199L })
    void returnsZeroForMissingDetailsOrMissingJoinedClient(final long detailId) {
        final Page<AccountTransferData> result = service.retrieveAll(SearchParameters.builder().limit(1).build(), detailId);
        assertThat(result.getPageItems()).isEmpty();
        assertThat(result.getTotalFilteredRecords()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 2, 5 })
    void countsAllFilteredTransfersEvenPastTheLastPage(final int offset) {
        final SearchParameters search = SearchParameters.builder().orderBy("id").limit(2).offset(offset).build();
        final Page<AccountTransferData> result = service.retrieveAll(search, SAVINGS_TO_LOAN);
        final List<Long> expected = switch (offset) {
            case 0 -> List.of(8201L, 8202L);
            case 1 -> List.of(8202L);
            default -> List.of();
        };
        assertThat(result.getPageItems()).extracting(AccountTransferData::getId).containsExactlyElementsOf(expected);
        assertThat(result.getTotalFilteredRecords()).isEqualTo(2);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0, 1 })
    void rejectsNegativeOffsetBeforeReadingTransfers(final Integer limit) {
        assertThatThrownBy(() -> SearchParameters.builder().limit(limit).offset(-1).build())
                .isInstanceOfSatisfying(PlatformApiDataValidationException.class, error -> {
                    assertThat(error.getErrors().getFirst().getParameterName()).isEqualTo("offset");
                    assertThat(error.getErrors().getFirst().getUserMessageGlobalisationCode())
                            .isEqualTo("validation.msg.pagination.offset.must.not.be.negative");
                });
    }

    @ParameterizedTest
    @CsvSource({ "id + 1,ASC", ",sideways", "blocked,sideways" })
    void rejectsInvalidSortSyntaxEvenWithoutAnOrderColumn(final String column, final String direction) {
        final SearchParameters search = SearchParameters.builder().orderBy(column).sortOrder(direction).build();
        assertThatThrownBy(() -> service.retrieveAll(search, null)).isInstanceOf(InputValidationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = { "unknownColumn", "att.missing", "id,unknownColumn", "name", "amount", "transaction_date",
            "account_transfer_details_id,id", "fromloantran.id,id", "toloantran.id,id", "fromSavingsAccountTransactionType,id",
            "toSavingsAccountTransactionId,id" })
    void rejectsUnsupportedSortColumns(final String column) {
        final SearchParameters search = SearchParameters.builder().orderBy(column).build();
        assertThatThrownBy(() -> service.retrieveAll(search, null)).isInstanceOf(InputValidationException.class);
    }

    @ParameterizedTest
    @CsvSource({ "transferDescription,DESC", "id,asc" })
    void appliesTheColumnProfileToActiveOrdering(final String orderBy, final String sortOrder) {
        final SearchParameters search = SearchParameters.builder().orderBy(orderBy).sortOrder(sortOrder).build();
        assertThatThrownBy(() -> service.retrieveAll(search, null)).isInstanceOf(SqlValidationException.class);
    }

    @Test
    void skipsColumnValidationForDirectionWithoutAnOrderKey() {
        final SearchParameters search = SearchParameters.builder().sortOrder("asc").build();
        assertThat(service.retrieveAll(search, SAVINGS_TO_LOAN).getTotalFilteredRecords()).isEqualTo(2);
    }

    @Test
    void validatesExternalIdEvenThoughItIsNotAFilter() {
        final SearchParameters search = SearchParameters.builder().externalId("blocked").build();
        assertThatThrownBy(() -> service.retrieveAll(search, null)).isInstanceOf(SqlValidationException.class);
    }

    @Test
    void prefersSavingsWhenBothAccountsExistAndAllowsAnAbsentDestination() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertDetails(8165L, TO_CLIENT, SAVINGS, LOAN, null, null);
            insertTransfer(8207L, 8165L, DATE, "18", false);
            final AccountTransferData item = service.retrieveAll(SearchParameters.builder().build(), 8165L).getPageItems().getFirst();
            assertThat(item.getFromAccount().getId()).isEqualTo(SAVINGS);
            assertThat(item.getFromAccountType().getId()).isEqualTo(2L);
            assertThat(item.getToAccount()).isNull();
            assertThat(item.getToAccountType()).isNull();
            status.setRollbackOnly();
        });
    }

    @Test
    void rejectsANonNullTimeWithoutAnOffset() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            queryFactory.update(mAccountTransferTransaction).setNull(mAccountTransferTransaction.transactionTimeOffset)
                    .where(mAccountTransferTransaction.id.eq(8201L)).execute();
            final SearchParameters search = SearchParameters.builder().build();
            assertThatThrownBy(() -> service.retrieveAll(search, SAVINGS_TO_LOAN)).isInstanceOf(NullPointerException.class);
        });
    }

    @Test
    void joinsTheCallerTransactionForBothPageAndCount() {
        final SearchParameters search = SearchParameters.builder().orderBy("id").sortOrder("DESC").limit(1).build();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertTransfer(8206L, SAVINGS_TO_LOAN, DATE, "12", false);
            final Page<AccountTransferData> result = service.retrieveAll(search, SAVINGS_TO_LOAN);
            assertThat(result.getPageItems()).extracting(AccountTransferData::getId).containsExactly(8206L);
            assertThat(result.getTotalFilteredRecords()).isEqualTo(3);
            status.setRollbackOnly();
        });
        final Page<AccountTransferData> result = service.retrieveAll(search, SAVINGS_TO_LOAN);
        assertThat(result.getPageItems()).extracting(AccountTransferData::getId).containsExactly(8202L);
        assertThat(result.getTotalFilteredRecords()).isEqualTo(2);
    }

    private void insertClient(final long office, final long client, final String officeName, final String clientName) {
        queryFactory.insert(mOffice).set(mOffice.id, office).set(mOffice.name, officeName).set(mOffice.openingDate, Date.valueOf(DATE))
                .execute();
        queryFactory.insert(mClient).set(mClient.id, client).set(mClient.accountNo, "client-" + client).set(mClient.officeId, office)
                .set(mClient.displayName, clientName).set(mClient.statusEnum, 300).set(mClient.isStaff, false).set(mClient.createdBy, 1L)
                .set(mClient.createdOnUtc, CREATED).set(mClient.lastModifiedBy, 1L).set(mClient.lastModifiedOnUtc, CREATED).execute();
    }

    private void insertSavings(final long id, final String accountNo) {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, accountNo)
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.submittedonDate, Date.valueOf(DATE)).set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO)
                .set(mSavingsAccount.interestCompoundingPeriodEnum, 1).set(mSavingsAccount.interestCalculationTypeEnum, 1)
                .set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365).set(mSavingsAccount.createdBy, 1L)
                .set(mSavingsAccount.createdOnUtc, CREATED).set(mSavingsAccount.lastModifiedBy, 1L)
                .set(mSavingsAccount.lastModifiedOnUtc, CREATED).execute();
    }

    private void insertLoan() {
        queryFactory.insert(mLoan).set(mLoan.id, LOAN).set(mLoan.accountNo, "loan").set(mLoan.loanStatusId, 100).set(mLoan.loanTypeEnum, 1)
                .set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2).set(mLoan.principalAmountProposed, BigDecimal.TEN)
                .set(mLoan.principalAmount, BigDecimal.TEN).set(mLoan.approvedPrincipal, BigDecimal.TEN)
                .set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0).set(mLoan.repayEvery, 1)
                .set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 1).set(mLoan.amortizationMethodEnum, 1)
                .set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, CREATED).set(mLoan.lastModifiedBy, 1L)
                .set(mLoan.lastModifiedOnUtc, CREATED).execute();
    }

    private void insertDetails(final long id, final Long toClient, final Long fromSavings, final Long fromLoan, final Long toSavings,
            final Long toLoan) {
        queryFactory.insert(mAccountTransferDetails).set(mAccountTransferDetails.id, id)
                .set(mAccountTransferDetails.fromOfficeId, FROM_OFFICE).set(mAccountTransferDetails.toOfficeId, TO_OFFICE)
                .set(mAccountTransferDetails.fromClientId, FROM_CLIENT).set(mAccountTransferDetails.toClientId, toClient)
                .set(mAccountTransferDetails.fromSavingsAccountId, fromSavings).set(mAccountTransferDetails.fromLoanAccountId, fromLoan)
                .set(mAccountTransferDetails.toSavingsAccountId, toSavings).set(mAccountTransferDetails.toLoanAccountId, toLoan).execute();
    }

    private void insertTransfer(final long id, final long detail, final LocalDate date, final String amount, final boolean reversed) {
        queryFactory.insert(mAccountTransferTransaction).set(mAccountTransferTransaction.id, id)
                .set(mAccountTransferTransaction.accountTransferDetailsId, detail)
                .set(mAccountTransferTransaction.transactionDate, Date.valueOf(date)).set(mAccountTransferTransaction.currencyCode, "USD")
                .set(mAccountTransferTransaction.currencyDigits, 2).set(mAccountTransferTransaction.amount, new BigDecimal(amount))
                .set(mAccountTransferTransaction.description, "Transfer " + id).set(mAccountTransferTransaction.isReversed, reversed)
                .execute();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(FineractProperties.class)
    static class TestConfig {

        @Bean
        DatabaseSpecificSQLGenerator sqlGenerator(final DatabaseTypeResolver resolver) {
            return new DatabaseSpecificSQLGenerator(resolver, mock(RoutingDataSource.class));
        }
    }
}
