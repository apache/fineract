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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargePaymentMode;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.charge.service.ChargeDropdownReadPlatformService;
import org.apache.fineract.portfolio.common.service.DropdownReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountDomainService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueInstallmentCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.OverdueLoanScheduleData;
import org.apache.fineract.portfolio.loanaccount.service.adjustment.LoanAdjustmentService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Verifies {@link LoanChargeReadPlatformServiceImpl#retrieveOverdueInstallmentChargeFrequencyNumber} and its
 * integration with {@link LoanOverdueChargeWritePlatformService#applyOverdueChargesForLoan} when a rescheduled
 * installment becomes overdue again after its new due date.
 */
class LoanChargeReadPlatformServiceImplTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, null);
    private static final LocalDate FROM_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate ORIGINAL_DUE_DATE = LocalDate.of(2026, 2, 1);
    private static final LocalDate NEW_DUE_DATE = LocalDate.of(2026, 3, 1);
    private static final LocalDate RE_OVERDUE_BUSINESS_DATE = LocalDate.of(2026, 3, 2);

    private LoanChargeReadPlatformServiceImpl readService;
    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, RE_OVERDUE_BUSINESS_DATE)));

        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));

        readService = new LoanChargeReadPlatformServiceImpl(mock(JdbcTemplate.class), mock(ChargeDropdownReadPlatformService.class),
                mock(DropdownReadPlatformService.class), mock(LoanChargeRepository.class));
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
        ThreadLocalContextUtil.reset();
    }

    @Test
    void shouldIgnoreWaivedOverdueChargeDatedBeforeRescheduledInstallmentDueDate() {
        Loan loan = mock(Loan.class);
        Charge chargeDefinition = mock(Charge.class);
        LoanRepaymentScheduleInstallment rescheduledInstallment = new LoanRepaymentScheduleInstallment(loan, 1, FROM_DATE, NEW_DUE_DATE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);

        LoanCharge earlierWaived = createOverdueCharge(chargeDefinition, rescheduledInstallment, ORIGINAL_DUE_DATE, 1);
        earlierWaived.waive(USD, null);

        when(loan.getLoanCharges()).thenReturn(Set.of(earlierWaived));

        Collection<Integer> frequencies = readService.retrieveOverdueInstallmentChargeFrequencyNumber(loan, chargeDefinition, 1);

        assertThat(frequencies).isEmpty();
    }

    @Test
    void shouldStillCountWaivedOverdueChargeDatedOnInstallmentDueDate() {
        Loan loan = mock(Loan.class);
        Charge chargeDefinition = mock(Charge.class);
        LoanRepaymentScheduleInstallment nonRescheduledInstallment = new LoanRepaymentScheduleInstallment(loan, 1, FROM_DATE,
                ORIGINAL_DUE_DATE, BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);

        LoanCharge waivedOnCurrentDueDate = createOverdueCharge(chargeDefinition, nonRescheduledInstallment, ORIGINAL_DUE_DATE, 1);
        waivedOnCurrentDueDate.waive(USD, null);

        when(loan.getLoanCharges()).thenReturn(Set.of(waivedOnCurrentDueDate));

        Collection<Integer> frequencies = readService.retrieveOverdueInstallmentChargeFrequencyNumber(loan, chargeDefinition, 1);

        assertThat(frequencies).containsExactly(1);
    }

    @Test
    void shouldStillCountWaivedOverdueChargeDatedAfterInstallmentDueDate() {
        Loan loan = mock(Loan.class);
        Charge chargeDefinition = mock(Charge.class);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, FROM_DATE, NEW_DUE_DATE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);

        LoanCharge waivedAfterNewDueDate = createOverdueCharge(chargeDefinition, installment, NEW_DUE_DATE.plusDays(2), 1);
        waivedAfterNewDueDate.waive(USD, null);

        when(loan.getLoanCharges()).thenReturn(Set.of(waivedAfterNewDueDate));

        Collection<Integer> frequencies = readService.retrieveOverdueInstallmentChargeFrequencyNumber(loan, chargeDefinition, 1);

        assertThat(frequencies).containsExactly(1);
    }

    @Test
    void shouldStillCountActiveUnwaivedOverdueChargeDatedBeforeNewDueDate() {
        Loan loan = mock(Loan.class);
        Charge chargeDefinition = mock(Charge.class);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, FROM_DATE, NEW_DUE_DATE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);

        LoanCharge activeUnwaived = createOverdueCharge(chargeDefinition, installment, ORIGINAL_DUE_DATE, 1);

        when(loan.getLoanCharges()).thenReturn(Set.of(activeUnwaived));

        Collection<Integer> frequencies = readService.retrieveOverdueInstallmentChargeFrequencyNumber(loan, chargeDefinition, 1);

        assertThat(frequencies).containsExactly(1);
    }

    @Test
    void shouldReturnOnlyPostRescheduleFrequencyWhenMixedWithEarlierWaivedCharge() {
        Loan loan = mock(Loan.class);
        Charge chargeDefinition = mock(Charge.class);
        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, FROM_DATE, NEW_DUE_DATE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);

        LoanCharge earlierWaived = createOverdueCharge(chargeDefinition, installment, ORIGINAL_DUE_DATE, 1);
        earlierWaived.waive(USD, null);
        LoanCharge newerActive = createOverdueCharge(chargeDefinition, installment, NEW_DUE_DATE, 2);

        Set<LoanCharge> charges = new LinkedHashSet<>();
        charges.add(earlierWaived);
        charges.add(newerActive);
        when(loan.getLoanCharges()).thenReturn(charges);

        Collection<Integer> frequencies = readService.retrieveOverdueInstallmentChargeFrequencyNumber(loan, chargeDefinition, 1);

        assertThat(frequencies).containsExactly(2);
    }

    @Test
    void applyOverdueChargesForLoanShouldReapplyPenaltyAfterRescheduledInstallmentBecomesOverdueAgain() {
        Long loanId = 42L;
        Long chargeId = 7L;

        Loan loan = mock(Loan.class);
        LoanProduct loanProduct = mock(LoanProduct.class);
        Charge chargeDefinition = mock(Charge.class);
        when(chargeDefinition.getChargeTimeType()).thenReturn(ChargeTimeType.OVERDUE_INSTALLMENT.getValue());
        when(chargeDefinition.isLoanCharge()).thenReturn(true);
        when(chargeDefinition.feeFrequency()).thenReturn(null);
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        when(loanProduct.getCharges()).thenReturn(List.of(chargeDefinition));
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(false);
        when(loan.isProgressiveSchedule()).thenReturn(false);

        LoanRepaymentScheduleInstallment rescheduledInstallment = new LoanRepaymentScheduleInstallment(loan, 1, FROM_DATE, NEW_DUE_DATE,
                BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(rescheduledInstallment));
        when(loan.fetchRepaymentScheduleInstallment(1)).thenReturn(rescheduledInstallment);

        // Pre-reschedule overdue penalty was applied on ORIGINAL_DUE_DATE (freq 1) and waived
        LoanCharge earlierWaivedPenalty = createOverdueCharge(chargeDefinition, rescheduledInstallment, ORIGINAL_DUE_DATE, 1);
        earlierWaivedPenalty.waive(USD, null);
        when(loan.getLoanCharges()).thenReturn(Set.of(earlierWaivedPenalty));

        LoanAssembler loanAssembler = mock(LoanAssembler.class);
        when(loanAssembler.assembleFrom(loanId)).thenReturn(loan);
        ChargeRepositoryWrapper chargeRepository = mock(ChargeRepositoryWrapper.class);
        when(chargeRepository.findOneWithNotFoundDetection(chargeId)).thenReturn(chargeDefinition);
        ConfigurationDomainService configurationDomainService = mock(ConfigurationDomainService.class);
        when(configurationDomainService.retrievePenaltyWaitPeriod()).thenReturn(0L);
        when(configurationDomainService.retrieveGraceOnPenaltyPostingPeriod()).thenReturn(0L);

        LoanCharge newPenalty = new LoanCharge();
        newPenalty.setChargeTime(ChargeTimeType.OVERDUE_INSTALLMENT.getValue());
        newPenalty.setChargeCalculation(ChargeCalculationType.FLAT.getValue());
        newPenalty.setChargePaymentMode(ChargePaymentMode.REGULAR.getValue());
        newPenalty.setAmount(BigDecimal.valueOf(50));
        newPenalty.setAmountOutstanding(BigDecimal.valueOf(50));
        newPenalty.setDueDate(NEW_DUE_DATE);

        LoanChargeAssembler loanChargeAssembler = mock(LoanChargeAssembler.class);
        when(loanChargeAssembler.createNewFromJson(eq(loan), eq(chargeDefinition), any(JsonCommand.class), eq(NEW_DUE_DATE)))
                .thenReturn(newPenalty);
        LoanChargeWriteHelper loanChargeWriteHelper = mock(LoanChargeWriteHelper.class);
        LoanAccountService loanAccountService = mock(LoanAccountService.class);
        when(loanAccountService.saveAndFlushLoanWithDataIntegrityViolationChecks(loan)).thenReturn(loan);

        LoanOverdueChargeWritePlatformService overdueWriteService = new LoanOverdueChargeWritePlatformService(loanAssembler,
                chargeRepository, mock(BusinessEventNotifierService.class), mock(LoanRepositoryWrapper.class),
                mock(LoanAccountDomainService.class), mock(LoanChargeRepository.class), mock(LoanWritePlatformService.class),
                mock(LoanUtilService.class), readService, new FromJsonHelper(), configurationDomainService, loanChargeAssembler,
                mock(LoanAccrualsProcessingService.class), mock(LoanScheduleService.class), mock(ReprocessLoanTransactionsService.class),
                loanAccountService, mock(LoanAdjustmentService.class), loanChargeWriteHelper);

        OverdueLoanScheduleData overdueData = new OverdueLoanScheduleData(loanId, chargeId, "2026-03-01", BigDecimal.valueOf(50),
                "yyyy-MM-dd", "en", BigDecimal.valueOf(1000), BigDecimal.valueOf(100), 1);

        overdueWriteService.applyOverdueChargesForLoan(loanId, List.of(overdueData));

        verify(loanChargeWriteHelper).addCharge(loan, chargeDefinition, newPenalty);
        assertThat(newPenalty.getOverdueInstallmentCharge()).isNotNull();
        assertThat(newPenalty.getOverdueInstallmentCharge().getFrequencyNumber()).isEqualTo(1);
    }

    private static LoanCharge createOverdueCharge(Charge chargeDefinition, LoanRepaymentScheduleInstallment installment, LocalDate dueDate,
            int frequencyNumber) {
        LoanCharge charge = new LoanCharge();
        charge.setCharge(chargeDefinition);
        charge.setChargeTime(ChargeTimeType.OVERDUE_INSTALLMENT.getValue());
        charge.setChargeCalculation(ChargeCalculationType.FLAT.getValue());
        charge.setPenaltyCharge(true);
        charge.setActive(true);
        charge.setDueDate(dueDate);
        charge.setAmount(BigDecimal.valueOf(50));
        charge.setAmountOrPercentage(BigDecimal.valueOf(50));
        charge.setAmountOutstanding(BigDecimal.valueOf(50));
        charge.updateOverdueInstallmentCharge(new LoanOverdueInstallmentCharge(charge, installment, frequencyNumber));
        return charge;
    }
}
