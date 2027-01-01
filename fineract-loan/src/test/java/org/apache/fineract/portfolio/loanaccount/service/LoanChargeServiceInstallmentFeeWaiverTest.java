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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargePaidBy;
import org.apache.fineract.portfolio.loanaccount.domain.LoanInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/**
 * The installment charges that an installment fee is recalculated into are made anew, so the installment fee waivers on
 * the regular installments of a progressive loan must be waived on them again.
 */
class LoanChargeServiceInstallmentFeeWaiverTest {

    private static final LocalDate DISBURSEMENT_DATE = LocalDate.of(2026, 4, 14);
    private static final LocalDate RE_AGE_DATE = LocalDate.of(2026, 8, 20);

    private final LoanChargeService service = buildService(mock(ChargeTaxApplicationService.class));
    private final Loan loan = mock(Loan.class);
    private final LoanCharge loanCharge = mock(LoanCharge.class);
    private final Set<LoanInstallmentCharge> installmentCharges = new HashSet<>();
    private final List<LoanTransaction> transactions = new ArrayList<>();
    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));

        final List<LoanRepaymentScheduleInstallment> installments = new ArrayList<>();
        for (int number = 1; number <= 3; number++) {
            installments.add(new LoanRepaymentScheduleInstallment(loan, number, DISBURSEMENT_DATE.plusMonths(number - 1L),
                    DISBURSEMENT_DATE.plusMonths(number), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.valueOf(2), BigDecimal.ZERO,
                    false, null, BigDecimal.ZERO));
        }
        when(loan.getRepaymentScheduleInstallments()).thenReturn(installments);
        when(loan.getLoanTransactions()).thenReturn(transactions);
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        when(loan.isProgressiveSchedule()).thenReturn(true);
        when(loanCharge.getLoan()).thenReturn(loan);
        when(loanCharge.getId()).thenReturn(1L);
        when(loanCharge.isInstalmentFee()).thenReturn(true);
        when(loanCharge.getChargeCalculation()).thenReturn(ChargeCalculationType.FLAT);
        when(loanCharge.amountOrPercentage()).thenReturn(BigDecimal.valueOf(2));
        when(loanCharge.getLoanInstallmentCharge()).thenReturn(installmentCharges);
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
    }

    @Test
    void waivesTheInstallmentChargesAgain() {
        transactions.add(waiver(20L, RE_AGE_DATE, loanCharge, 2, "2"));
        transactions.add(waiver(21L, RE_AGE_DATE, loanCharge, 3, "0.5"));
        transactions.add(waiver(22L, RE_AGE_DATE, loanCharge, 3, "1"));

        service.updateInstallmentCharges(loanCharge);

        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "0", 2, "2", 3, "1.5"));
        assertThat(installmentCharge(2).isWaived()).isTrue();
        assertThat(installmentCharge(3).getAmountOutstanding()).isEqualByComparingTo("0.5");
    }

    @Test
    void leavesOutReversedWaiversAndWaiversOfOtherLoanCharges() {
        final LoanTransaction reversed = waiver(20L, RE_AGE_DATE, loanCharge, 2, "2");
        when(reversed.isNotReversed()).thenReturn(false);
        transactions.add(reversed);
        final LoanCharge otherLoanCharge = mock(LoanCharge.class);
        when(otherLoanCharge.getId()).thenReturn(2L);
        transactions.add(waiver(21L, RE_AGE_DATE, otherLoanCharge, 3, "2"));

        service.updateInstallmentCharges(loanCharge);

        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "0", 2, "0", 3, "0"));
    }

    @Test
    void leavesOutWaiversMadeAfterTheFirstReAge() {
        final LoanTransaction reAge = mock(LoanTransaction.class);
        when(reAge.isReAge()).thenReturn(true);
        when(reAge.getId()).thenReturn(30L);
        when(reAge.getTransactionDate()).thenReturn(RE_AGE_DATE);
        transactions.add(reAge);
        final LoanTransaction before = waiver(29L, RE_AGE_DATE, loanCharge, 2, "2");
        when(before.isMadeAfter(reAge)).thenReturn(false);
        transactions.add(before);
        // made on an installment of the re-age, which the transaction processor waives again when it replays the re-age
        final LoanTransaction after = waiver(31L, RE_AGE_DATE, loanCharge, 3, "2");
        when(after.isMadeAfter(reAge)).thenReturn(true);
        transactions.add(after);

        service.updateInstallmentCharges(loanCharge);

        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "0", 2, "2", 3, "0"));
    }

    /**
     * When a transaction is replayed, the installment charges due from its date are made anew, the earlier ones are
     * kept as they are.
     */
    @Test
    void waivesTheInstallmentChargesMadeAnewFromTheDateAgain() {
        service.updateInstallmentCharges(loanCharge);
        installmentCharge(1).waive(new BigDecimal("0.5"));
        installmentCharge(2).waive(BigDecimal.valueOf(2));
        transactions.add(waiver(20L, RE_AGE_DATE, loanCharge, 1, "0.5"));
        transactions.add(waiver(21L, RE_AGE_DATE, loanCharge, 2, "2"));

        service.updateInstallmentCharges(loanCharge, DISBURSEMENT_DATE.plusMonths(2));

        assertThat(installmentCharges).hasSize(3);
        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "0.5", 2, "2", 3, "0"));
        assertThat(installmentCharge(2).isWaived()).isTrue();
        assertThat(installmentCharge(1).getAmountOutstanding()).isEqualByComparingTo("1.5");
    }

    /**
     * A waiver made on an installment of a re-age that was undone: the installment is gone, the regular installments
     * take the waiver, from the first.
     */
    @Test
    void waivesAWaiverOfAnInstallmentThatIsGoneOnTheOtherInstallments() {
        transactions.add(waiver(20L, RE_AGE_DATE, loanCharge, 7, "3"));

        service.updateInstallmentCharges(loanCharge);

        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "2", 2, "1", 3, "0"));
    }

    @Test
    void waivesWhatItsInstallmentCannotTakeOnTheOtherInstallments() {
        transactions.add(waiver(20L, RE_AGE_DATE, loanCharge, 2, "3"));

        service.updateInstallmentCharges(loanCharge);

        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "1", 2, "2", 3, "0"));
    }

    @Test
    void leavesTheInstallmentChargesOfOtherLoansAlone() {
        when(loan.isProgressiveSchedule()).thenReturn(false);
        transactions.add(waiver(20L, RE_AGE_DATE, loanCharge, 2, "2"));

        service.updateInstallmentCharges(loanCharge);

        assertThat(waivedByInstallmentNumber()).containsExactlyInAnyOrderEntriesOf(Map.of(1, "0", 2, "0", 3, "0"));
    }

    private static LoanTransaction waiver(final Long id, final LocalDate date, final LoanCharge waivedLoanCharge,
            final Integer installmentNumber, final String amount) {
        final LoanTransaction waiver = mock(LoanTransaction.class);
        when(waiver.getId()).thenReturn(id);
        when(waiver.getTransactionDate()).thenReturn(date);
        when(waiver.isWaiveCharge()).thenReturn(true);
        when(waiver.isNotReversed()).thenReturn(true);
        final LoanChargePaidBy paidBy = mock(LoanChargePaidBy.class);
        when(paidBy.getLoanCharge()).thenReturn(waivedLoanCharge);
        when(paidBy.getInstallmentNumber()).thenReturn(installmentNumber);
        when(paidBy.getAmount()).thenReturn(new BigDecimal(amount));
        when(waiver.getLoanChargesPaid()).thenReturn(new LinkedHashSet<>(List.of(paidBy)));
        return waiver;
    }

    private Map<Integer, String> waivedByInstallmentNumber() {
        return installmentCharges.stream().collect(Collectors.toMap(charge -> charge.getInstallment().getInstallmentNumber(),
                charge -> charge.getAmountWaived() == null ? "0" : charge.getAmountWaived().stripTrailingZeros().toPlainString()));
    }

    private LoanInstallmentCharge installmentCharge(final Integer installmentNumber) {
        return installmentCharges.stream().filter(charge -> installmentNumber.equals(charge.getInstallment().getInstallmentNumber()))
                .findFirst().orElseThrow();
    }

    private static LoanChargeService buildService(final ChargeTaxApplicationService taxService) {
        LoanChargeValidator validator = mock(LoanChargeValidator.class);
        LoanLifecycleStateMachine stateMachine = mock(LoanLifecycleStateMachine.class);

        LoanChargeCalculationService calculation = new LoanChargeCalculationService(mock(LoanScheduleGeneratorService.class));
        LoanInstallmentChargeService installment = new LoanInstallmentChargeService();
        LoanChargePaymentService payment = new LoanChargePaymentService(validator, mock(LoanTransactionProcessingService.class),
                stateMachine);
        LoanChargeStateService state = new LoanChargeStateService(validator, taxService, mock(LoanBalanceService.class), stateMachine,
                calculation, installment);

        return new LoanChargeService(calculation, installment, payment, state);
    }
}
