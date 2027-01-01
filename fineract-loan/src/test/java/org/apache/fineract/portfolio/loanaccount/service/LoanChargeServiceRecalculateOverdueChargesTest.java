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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

/**
 * Verifies that {@link LoanChargeService#recalculateAllCharges(Loan)} does not alter or deactivate waived overdue
 * installment charges (flat or percentage-based) on either cumulative or progressive loans during reschedule approval,
 * while still recalculating active non-waived overdue charges.
 */
class LoanChargeServiceRecalculateOverdueChargesTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, null);
    private static final LocalDate DISBURSEMENT_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate ORIGINAL_DUE_DATE = LocalDate.of(2026, 2, 1);
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 2, 10);
    private static final LocalDate RESCHEDULED_FUTURE_DUE_DATE = LocalDate.of(2026, 3, 1);
    private static final LocalDate RESCHEDULED_PAST_DUE_DATE = LocalDate.of(2026, 2, 5);

    private LoanChargeService loanChargeService;
    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(java.util.Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));

        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));

        loanChargeService = new LoanChargeService(mock(LoanChargeValidator.class), mock(LoanTransactionProcessingService.class),
                mock(LoanLifecycleStateMachine.class), mock(LoanBalanceService.class), mock(LoanScheduleGeneratorService.class),
                mock(ChargeTaxApplicationService.class));
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest(name = "progressive={0}")
    @ValueSource(booleans = { false, true })
    void recalculateAllChargesShouldPreserveWaivedPercentageOverdueChargeWhenDueDateMovedToFuture(boolean progressive) {
        Loan loan = mockLoan(progressive);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, DISBURSEMENT_DATE,
                RESCHEDULED_FUTURE_DUE_DATE, BigDecimal.valueOf(1200), BigDecimal.valueOf(150), BigDecimal.ZERO, BigDecimal.ZERO, false,
                null);

        LoanCharge waivedPercentageCharge = createOverdueCharge(loan, installment, ChargeCalculationType.PERCENT_OF_AMOUNT_AND_INTEREST,
                BigDecimal.valueOf(5), BigDecimal.valueOf(1100), BigDecimal.valueOf(55), ORIGINAL_DUE_DATE);
        waivedPercentageCharge.waive(USD, null);

        when(loan.getActiveCharges()).thenReturn(Set.of(waivedPercentageCharge));

        loanChargeService.recalculateAllCharges(loan);

        // Must NOT be deactivated even though the rescheduled installment due date is now after business date
        assertThat(waivedPercentageCharge.isActive()).isTrue();
        assertThat(waivedPercentageCharge.isWaived()).isTrue();
        assertThat(waivedPercentageCharge.getAmount()).isEqualByComparingTo("55.00");
        assertThat(waivedPercentageCharge.getAmountWaived()).isEqualByComparingTo("55.00");
        assertThat(waivedPercentageCharge.getAmountOutstanding()).isEqualByComparingTo("0.00");

        // Verify schedule charge reprocessing keeps waived penalty balanced with zero outstanding
        new LoanRepaymentScheduleProcessingWrapper().reprocess(USD, DISBURSEMENT_DATE, List.of(installment),
                Set.of(waivedPercentageCharge));
        assertThat(installment.getPenaltyChargesCharged(USD).getAmount()).isEqualByComparingTo("55.00");
        assertThat(installment.getPenaltyChargesWaived(USD).getAmount()).isEqualByComparingTo("55.00");
        assertThat(installment.getPenaltyChargesOutstanding(USD).getAmount()).isEqualByComparingTo("0.00");
    }

    @ParameterizedTest(name = "progressive={0}")
    @ValueSource(booleans = { false, true })
    void recalculateAllChargesShouldPreserveWaivedPercentageOverdueChargeWhenDueDateRemainsInPastWithChangedAmount(boolean progressive) {
        Loan loan = mockLoan(progressive);
        // Rescheduled installment due date is still before business date, and principal+interest changed (1000+100 ->
        // 1500+200)
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, DISBURSEMENT_DATE,
                RESCHEDULED_PAST_DUE_DATE, BigDecimal.valueOf(1500), BigDecimal.valueOf(200), BigDecimal.ZERO, BigDecimal.ZERO, false,
                null);

        // Original 5% of 1100 = 55, waived in full
        LoanCharge waivedPercentageCharge = createOverdueCharge(loan, installment, ChargeCalculationType.PERCENT_OF_AMOUNT_AND_INTEREST,
                BigDecimal.valueOf(5), BigDecimal.valueOf(1100), BigDecimal.valueOf(55), ORIGINAL_DUE_DATE);
        waivedPercentageCharge.waive(USD, null);

        when(loan.getActiveCharges()).thenReturn(Set.of(waivedPercentageCharge));

        loanChargeService.recalculateAllCharges(loan);

        // Must NOT recompute to 5% of 1700 = 85 (which would leak 30 outstanding on a waived charge)
        assertThat(waivedPercentageCharge.isActive()).isTrue();
        assertThat(waivedPercentageCharge.isWaived()).isTrue();
        assertThat(waivedPercentageCharge.getAmount()).isEqualByComparingTo("55.00");
        assertThat(waivedPercentageCharge.getAmountWaived()).isEqualByComparingTo("55.00");
        assertThat(waivedPercentageCharge.getAmountOutstanding()).isEqualByComparingTo("0.00");

        new LoanRepaymentScheduleProcessingWrapper().reprocess(USD, DISBURSEMENT_DATE, List.of(installment),
                Set.of(waivedPercentageCharge));
        assertThat(installment.getPenaltyChargesCharged(USD).getAmount()).isEqualByComparingTo("55.00");
        assertThat(installment.getPenaltyChargesWaived(USD).getAmount()).isEqualByComparingTo("55.00");
        assertThat(installment.getPenaltyChargesOutstanding(USD).getAmount()).isEqualByComparingTo("0.00");
    }

    @ParameterizedTest(name = "progressive={0}")
    @ValueSource(booleans = { false, true })
    void recalculateAllChargesShouldPreserveWaivedFlatOverdueCharge(boolean progressive) {
        Loan loan = mockLoan(progressive);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, DISBURSEMENT_DATE,
                RESCHEDULED_FUTURE_DUE_DATE, BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false,
                null);

        LoanCharge waivedFlatCharge = createOverdueCharge(loan, installment, ChargeCalculationType.FLAT, BigDecimal.valueOf(25), null,
                BigDecimal.valueOf(25), ORIGINAL_DUE_DATE);
        waivedFlatCharge.waive(USD, null);

        when(loan.getActiveCharges()).thenReturn(Set.of(waivedFlatCharge));

        loanChargeService.recalculateAllCharges(loan);

        assertThat(waivedFlatCharge.isActive()).isTrue();
        assertThat(waivedFlatCharge.isWaived()).isTrue();
        assertThat(waivedFlatCharge.getAmount()).isEqualByComparingTo("25.00");
        assertThat(waivedFlatCharge.getAmountWaived()).isEqualByComparingTo("25.00");
        assertThat(waivedFlatCharge.getAmountOutstanding()).isEqualByComparingTo("0.00");

        new LoanRepaymentScheduleProcessingWrapper().reprocess(USD, DISBURSEMENT_DATE, List.of(installment), Set.of(waivedFlatCharge));
        assertThat(installment.getPenaltyChargesCharged(USD).getAmount()).isEqualByComparingTo("25.00");
        assertThat(installment.getPenaltyChargesWaived(USD).getAmount()).isEqualByComparingTo("25.00");
        assertThat(installment.getPenaltyChargesOutstanding(USD).getAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void recalculateAllChargesShouldStillRecalculateActiveNonWaivedPercentageOverdueCharge() {
        Loan loan = mockLoan(false);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, DISBURSEMENT_DATE,
                RESCHEDULED_PAST_DUE_DATE, BigDecimal.valueOf(1500), BigDecimal.valueOf(200), BigDecimal.ZERO, BigDecimal.ZERO, false,
                null);

        LoanCharge activePercentageCharge = createOverdueCharge(loan, installment, ChargeCalculationType.PERCENT_OF_AMOUNT_AND_INTEREST,
                BigDecimal.valueOf(5), BigDecimal.valueOf(1100), BigDecimal.valueOf(55), ORIGINAL_DUE_DATE);

        when(loan.getActiveCharges()).thenReturn(Set.of(activePercentageCharge));

        loanChargeService.recalculateAllCharges(loan);

        // Non-waived percentage charge recalculates to 5% of (1500 + 200) = 85
        assertThat(activePercentageCharge.isActive()).isTrue();
        assertThat(activePercentageCharge.isWaived()).isFalse();
        assertThat(activePercentageCharge.getAmount()).isEqualByComparingTo("85.00");
        assertThat(activePercentageCharge.getAmountOutstanding()).isEqualByComparingTo("85.00");
    }

    private static Loan mockLoan(boolean progressive) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.isProgressiveSchedule()).thenReturn(progressive);
        when(loan.getDisbursementDate()).thenReturn(DISBURSEMENT_DATE);
        when(loan.fetchNumberOfInstallmentsAfterExceptions()).thenReturn(1);
        return loan;
    }

    private static LoanCharge createOverdueCharge(Loan loan, LoanRepaymentScheduleInstallment installment,
            ChargeCalculationType calculationType, BigDecimal amountOrPercentage, BigDecimal amountPercentageAppliedTo, BigDecimal amount,
            LocalDate dueDate) {
        Charge chargeDefinition = mock(Charge.class);
        when(chargeDefinition.getTaxGroup()).thenReturn(null);

        LoanCharge loanCharge = new LoanCharge();
        loanCharge.setLoan(loan);
        loanCharge.setCharge(chargeDefinition);
        loanCharge.setChargeTime(ChargeTimeType.OVERDUE_INSTALLMENT.getValue());
        loanCharge.setChargeCalculation(calculationType.getValue());
        loanCharge.setPenaltyCharge(true);
        loanCharge.setActive(true);
        loanCharge.setDueDate(dueDate);
        loanCharge.setAmountOrPercentage(amountOrPercentage);
        if (calculationType.isPercentageBased()) {
            loanCharge.setPercentage(amountOrPercentage);
            loanCharge.setAmountPercentageAppliedTo(amountPercentageAppliedTo);
        }
        loanCharge.setAmount(amount);
        loanCharge.setAmountOutstanding(amount);
        loanCharge.updateOverdueInstallmentCharge(new LoanOverdueInstallmentCharge(loanCharge, installment, 1));
        return loanCharge;
    }
}
