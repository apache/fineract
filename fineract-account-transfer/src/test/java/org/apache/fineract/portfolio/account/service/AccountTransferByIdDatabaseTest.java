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
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetTime;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.portfolio.account.data.AccountTransferData;
import org.apache.fineract.portfolio.account.exception.AccountTransferNotFoundException;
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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestInstance(Lifecycle.PER_CLASS)
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ AccountTransfersReadPlatformServiceImpl.class, AccountTransfersMapper.class, DatabaseTypeResolver.class })
@MockitoBean(types = { ClientReadPlatformService.class, OfficeReadPlatformService.class, PortfolioAccountReadPlatformService.class,
        ColumnValidator.class, DatabaseSpecificSQLGenerator.class, PaginationHelper.class, SqlValidator.class })
class AccountTransferByIdDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate DATE = LocalDate.of(2026, 4, 3);
    private static final Timestamp CREATED = Timestamp.valueOf(DATE.atStartOfDay());
    private static final long FROM_OFFICE = 9111L;
    private static final long TO_OFFICE = 9112L;
    private static final long FROM_CLIENT = 9121L;
    private static final long TO_CLIENT = 9122L;
    private static final long SAVINGS = 9131L;
    private static final long OTHER_SAVINGS = 9132L;
    private static final long LOAN = 9141L;
    private static final long PAYMENT = 9151L;
    private static final int PAYMENT_TYPE = 9152;
    private static final long SAVINGS_TO_LOAN = 9161L;
    private static final long LOAN_TO_SAVINGS = 9162L;
    private static final long NO_CLIENT = 9163L;
    private static final long MIXED_SOURCE = 9164L;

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
            insertDetails(MIXED_SOURCE, TO_CLIENT, SAVINGS, LOAN, null, null);
            insertTransfer(9201L, SAVINGS_TO_LOAN, DATE, "31.234567", true);
            insertTransfer(9202L, SAVINGS_TO_LOAN, DATE, "10", false);
            insertTransfer(9203L, LOAN_TO_SAVINGS, DATE.plusDays(1), "21", false);
            insertTransfer(9204L, NO_CLIENT, DATE, "50", false);
            insertTransfer(9205L, MIXED_SOURCE, DATE.plusDays(2), "40", false);
            queryFactory.update(mAccountTransferTransaction).set(mAccountTransferTransaction.paymentDetailId, PAYMENT)
                    .set(mAccountTransferTransaction.transactionTime,
                            Expressions.timeTemplate(Time.class, "cast({0} as time(6))", "09:12:13.123456"))
                    .set(mAccountTransferTransaction.transactionTimeOffset, -12600).set(mAccountTransferTransaction.currencyMultiplesof, 5)
                    .where(mAccountTransferTransaction.id.eq(9201L)).execute();
        });
    }

    @AfterAll
    void removeTransfers() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mAccountTransferTransaction).where(mAccountTransferTransaction.id.in(9201L, 9202L, 9203L, 9204L, 9205L))
                    .execute();
            queryFactory.delete(mAccountTransferDetails)
                    .where(mAccountTransferDetails.id.in(SAVINGS_TO_LOAN, LOAN_TO_SAVINGS, NO_CLIENT, MIXED_SOURCE)).execute();
            queryFactory.delete(mPaymentDetail).where(mPaymentDetail.id.eq(PAYMENT)).execute();
            queryFactory.delete(mPaymentType).where(mPaymentType.id.eq(PAYMENT_TYPE)).execute();
            queryFactory.delete(mLoan).where(mLoan.id.eq(LOAN)).execute();
            queryFactory.delete(mSavingsAccount).where(mSavingsAccount.id.in(SAVINGS, OTHER_SAVINGS)).execute();
            queryFactory.delete(mClient).where(mClient.id.in(FROM_CLIENT, TO_CLIENT)).execute();
            queryFactory.delete(mOffice).where(mOffice.id.in(FROM_OFFICE, TO_OFFICE)).execute();
        });
    }

    @Test
    void mapsReversedTransferWithPaymentAndOffsetTimeByTransactionId() {
        final AccountTransferData transfer = service.retrieveOne(9201L);
        assertThat(transfer.getId()).isEqualTo(9201L);
        assertThat(transfer.getReversed()).isTrue();
        assertThat(transfer.getTransferDate()).isEqualTo(DATE);
        assertThat(transfer.getTransferTime()).isEqualTo(expectedTransferTime());
        assertThat(transfer.getTransferAmount()).isEqualTo(new BigDecimal("31.234567"));
        assertThat(transfer.getTransferDescription()).isEqualTo("Transfer 9201");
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
    }

    private OffsetTime expectedTransferTime() {
        if (databaseType.isPostgreSQL()) {
            return OffsetTime.parse("09:12:13.123456-03:30");
        }
        final Integer micros = new TransactionTemplate(transactionManager).execute(status -> queryFactory
                .select(Expressions.numberTemplate(Integer.class, "microsecond({0})", mAccountTransferTransaction.transactionTime))
                .from(mAccountTransferTransaction).where(mAccountTransferTransaction.id.eq(9201L)).fetchOne());
        assertThat(micros).isIn(0, 123456);
        return OffsetTime.parse("09:12:13-03:30").withNano(micros * 1000);
    }

    @Test
    void distinguishesTransfersWithTheSameDetailsAndPreservesAbsentFields() {
        final AccountTransferData other = service.retrieveOne(9202L);
        assertThat(other.getId()).isEqualTo(9202L);
        assertThat(other.getTransferAmount()).isEqualByComparingTo(BigDecimal.TEN);
        assertThat(other.getReversed()).isFalse();
        assertThat(other.getTransferTime()).isNull();
        assertThat(other.getPaymentDetailData()).isNull();
        assertThat(other.getCurrency().getInMultiplesOf()).isNull();
    }

    @Test
    void mapsLoanToSavings() {
        final AccountTransferData transfer = service.retrieveOne(9203L);
        assertThat(transfer.getFromAccount().getId()).isEqualTo(LOAN);
        assertThat(transfer.getFromAccount().getAccountNo()).isEqualTo("loan");
        assertThat(transfer.getFromAccountType().getId()).isEqualTo(1L);
        assertThat(transfer.getToAccount().getId()).isEqualTo(OTHER_SAVINGS);
        assertThat(transfer.getToAccount().getAccountNo()).isEqualTo("destination");
        assertThat(transfer.getToAccountType().getId()).isEqualTo(2L);
    }

    @Test
    void prefersSavingsWhenBothAccountsExistAndAllowsAnAbsentDestination() {
        final AccountTransferData transfer = service.retrieveOne(9205L);
        assertThat(transfer.getFromAccount().getId()).isEqualTo(SAVINGS);
        assertThat(transfer.getFromAccountType().getId()).isEqualTo(2L);
        assertThat(transfer.getToAccount()).isNull();
        assertThat(transfer.getToAccountType()).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = { 9204L, 9299L })
    void reportsNotFoundForNullUnknownOrMissingClient(final Long transferId) {
        final AccountTransferNotFoundException error = assertThrowsExactly(AccountTransferNotFoundException.class,
                () -> service.retrieveOne(transferId));
        assertThat(error.getGlobalisationMessageCode()).isEqualTo("error.msg.accounttransfer.id.invalid");
        assertThat(error.getDefaultUserMessage()).isEqualTo("Account transfer with identifier " + transferId + " does not exist");
        assertThat(error.getDefaultUserMessageArgs()).containsExactly(transferId);
        assertThat(error.getCause()).isExactlyInstanceOf(EmptyResultDataAccessException.class);
    }

    @Test
    void rejectsANonNullTimeWithoutAnOffset() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            queryFactory.update(mAccountTransferTransaction).setNull(mAccountTransferTransaction.transactionTimeOffset)
                    .where(mAccountTransferTransaction.id.eq(9201L)).execute();
            assertThatThrownBy(() -> service.retrieveOne(9201L)).isInstanceOf(NullPointerException.class);
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void seesUncommittedChangesAndRespectsCallerOutcome(final boolean rollback) {
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        try {
            transaction.executeWithoutResult(status -> {
                updateDescription("Updated");
                assertThat(service.retrieveOne(9202L).getTransferDescription()).isEqualTo("Updated");
                if (rollback) {
                    status.setRollbackOnly();
                }
            });
            assertThat(service.retrieveOne(9202L).getTransferDescription()).isEqualTo(rollback ? "Transfer 9202" : "Updated");
        } finally {
            transaction.executeWithoutResult(status -> updateDescription("Transfer 9202"));
        }
    }

    private void updateDescription(final String description) {
        queryFactory.update(mAccountTransferTransaction).set(mAccountTransferTransaction.description, description)
                .where(mAccountTransferTransaction.id.eq(9202L)).execute();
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
}
