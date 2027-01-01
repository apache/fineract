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

import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMPortfolioAccountAssociations.mPortfolioAccountAssociations;
import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.account.domain.AccountAssociationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(AccountAssociationsReadPlatformServiceImpl.class)
class LinkedWithAnyActiveAccountDatabaseTest extends QuerydslDatabaseTest {

    private static final long SAVINGS_ID = 7101L;
    private static final long OTHER_SAVINGS_ID = 7102L;
    private static final long ACCOUNT_ID = 7103L;
    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);

    private final AccountAssociationsReadPlatformService service;
    private final SQLQueryFactory queryFactory;

    @Test
    void returnsFalseWithoutAssociations() {
        assertThat(service.isLinkedWithAnyActiveAccount(SAVINGS_ID)).isFalse();
    }

    @Transactional
    @ParameterizedTest
    @CsvSource({ "SUBMITTED_AND_PENDING_APPROVAL, true", "APPROVED, true", "ACTIVE, true", "TRANSFER_IN_PROGRESS, true",
            "TRANSFER_ON_HOLD, true", "CLOSED_OBLIGATIONS_MET, false", "OVERPAID, false" })
    void checksTheStatusOfALinkedLoan(final LoanStatus status, final boolean expected) {
        insertSavingsAccount(SAVINGS_ID, SavingsAccountStatusType.ACTIVE);
        insertLoan(status);
        insertAssociation(SAVINGS_ID, ACCOUNT_ID, null, AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION, true);

        assertThat(service.isLinkedWithAnyActiveAccount(SAVINGS_ID)).isEqualTo(expected);
    }

    @Transactional
    @ParameterizedTest
    @CsvSource({ "SUBMITTED_AND_PENDING_APPROVAL, true", "APPROVED, true", "ACTIVE, true", "TRANSFER_IN_PROGRESS, true",
            "TRANSFER_ON_HOLD, true", "CLOSED, false", "MATURED, false" })
    void checksTheStatusOfALinkedSavingsAccount(final SavingsAccountStatusType status, final boolean expected) {
        insertSavingsAccount(SAVINGS_ID, SavingsAccountStatusType.ACTIVE);
        insertSavingsAccount(ACCOUNT_ID, status);
        insertAssociation(SAVINGS_ID, null, ACCOUNT_ID, AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION, true);

        assertThat(service.isLinkedWithAnyActiveAccount(SAVINGS_ID)).isEqualTo(expected);
    }

    @Transactional
    @ParameterizedTest
    @CsvSource({ "true, true", "false, false" })
    void checksTheActiveFlagOfAGuarantorAssociation(final boolean active, final boolean expected) {
        insertSavingsAccount(SAVINGS_ID, SavingsAccountStatusType.ACTIVE);
        insertAssociation(SAVINGS_ID, null, null, AccountAssociationType.GUARANTOR_ACCOUNT_ASSOCIATION, active);

        assertThat(service.isLinkedWithAnyActiveAccount(SAVINGS_ID)).isEqualTo(expected);
    }

    @Test
    @Transactional
    void ignoresAssociationsOfOtherSavingsAccounts() {
        insertSavingsAccount(SAVINGS_ID, SavingsAccountStatusType.ACTIVE);
        insertSavingsAccount(OTHER_SAVINGS_ID, SavingsAccountStatusType.ACTIVE);
        insertLoan(LoanStatus.ACTIVE);
        insertAssociation(OTHER_SAVINGS_ID, ACCOUNT_ID, null, AccountAssociationType.LINKED_ACCOUNT_ASSOCIATION, true);

        assertThat(service.isLinkedWithAnyActiveAccount(SAVINGS_ID)).isFalse();
        assertThat(service.isLinkedWithAnyActiveAccount(OTHER_SAVINGS_ID)).isTrue();
    }

    private void insertAssociation(final long linkedSavingsId, final Long loanId, final Long savingsId, final AccountAssociationType type,
            final boolean active) {
        queryFactory.insert(mPortfolioAccountAssociations).set(mPortfolioAccountAssociations.loanAccountId, loanId)
                .set(mPortfolioAccountAssociations.savingsAccountId, savingsId)
                .set(mPortfolioAccountAssociations.linkedSavingsAccountId, linkedSavingsId)
                .set(mPortfolioAccountAssociations.associationTypeEnum, type.getValue()).set(mPortfolioAccountAssociations.isActive, active)
                .execute();
    }

    private void insertLoan(final LoanStatus status) {
        final Timestamp auditTime = Timestamp.valueOf(DATE.atStartOfDay());
        queryFactory.insert(mLoan).set(mLoan.id, ACCOUNT_ID).set(mLoan.accountNo, "linked-" + ACCOUNT_ID)
                .set(mLoan.loanStatusId, status.getValue()).set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD")
                .set(mLoan.currencyDigits, 2).set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, auditTime)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, auditTime).execute();
    }

    private void insertSavingsAccount(final long id, final SavingsAccountStatusType status) {
        final Timestamp auditTime = Timestamp.valueOf(DATE.atStartOfDay());
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, "linked-" + id)
                .set(mSavingsAccount.statusEnum, status.getValue()).set(mSavingsAccount.subStatusEnum, 0)
                .set(mSavingsAccount.accountTypeEnum, 1).set(mSavingsAccount.depositTypeEnum, 100)
                .set(mSavingsAccount.submittedonDate, Date.valueOf(DATE)).set(mSavingsAccount.currencyCode, "USD")
                .set(mSavingsAccount.currencyDigits, 2).set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO)
                .set(mSavingsAccount.interestCompoundingPeriodEnum, 1).set(mSavingsAccount.interestPostingPeriodEnum, 4)
                .set(mSavingsAccount.interestCalculationTypeEnum, 1).set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365)
                .set(mSavingsAccount.allowOverdraft, false).set(mSavingsAccount.enforceMinRequiredBalance, false)
                .set(mSavingsAccount.withholdTax, false).set(mSavingsAccount.isLienAllowed, false)
                .set(mSavingsAccount.accountBalanceDerived, BigDecimal.ZERO).set(mSavingsAccount.version, 1)
                .set(mSavingsAccount.createdBy, 1L).set(mSavingsAccount.createdOnUtc, auditTime).set(mSavingsAccount.lastModifiedBy, 1L)
                .set(mSavingsAccount.lastModifiedOnUtc, auditTime).execute();
    }
}
