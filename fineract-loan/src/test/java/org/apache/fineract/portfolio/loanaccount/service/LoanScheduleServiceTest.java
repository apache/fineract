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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

<<<<<<< HEAD
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
=======
import java.math.BigDecimal;
>>>>>>> 6745f524cc (FINERACT-3172: Extract loan date, balance, and interest recalculation calculators)
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModel;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanMapper;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
<<<<<<< HEAD
import org.junit.jupiter.api.AfterEach;
=======
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
>>>>>>> 6745f524cc (FINERACT-3172: Extract loan date, balance, and interest recalculation calculators)
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Which way {@link LoanScheduleService#regenerateScheduleForReprocessing} regenerates the schedule that the
 * transactions are replayed over, and which charges {@link LoanScheduleService#regenerateRepaymentSchedule}
 * recalculates for the regenerated installments.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanScheduleServiceTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 1, 16);

    @Mock
    private LoanChargeService loanChargeService;
    @Mock
    private ReprocessLoanTransactionsService reprocessLoanTransactionsService;
    @Mock
    private LoanMapper loanMapper;
    @Mock
    private LoanTransactionProcessingService loanTransactionProcessingService;
    @Mock
    private LoanScheduleComponent loanSchedule;
    @Mock
    private LoanTransactionRepository loanTransactionRepository;
    @Mock
    private ILoanUtilService loanUtilService;
    @Mock
    private ScheduleGeneratorDTO generatorDTO;
    @Mock
    private LoanScheduleModel scheduleModel;
    @Mock
    private Loan loan;

    @InjectMocks
    private LoanScheduleService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        when(detail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.TEN);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(detail);
        when(loan.isInterestRecalculationEnabled()).thenReturn(true);
        when(loan.isProgressiveSchedule()).thenReturn(true);
        when(loan.getActiveCharges()).thenReturn(Set.of());
        when(loanMapper.regenerateScheduleModel(generatorDTO, loan)).thenReturn(scheduleModel);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void progressiveLoanWithInterestRecalculationIsRegeneratedWithInterestRecalculation() {
        service.regenerateScheduleForReprocessing(loan, generatorDTO);

        verify(loanTransactionProcessingService).getRecalculatedSchedule(generatorDTO, loan);
        verify(loanMapper, never()).regenerateScheduleModel(any(), any());
    }

    /**
     * The interest recalculation variant regenerates nothing for a non performing loan, which would leave the replay
     * with the installments as they are stored, re-aged ones included.
     */
    @Test
    void progressiveNonPerformingLoanIsRegeneratedFromItsTerms() {
        when(loan.isNpa()).thenReturn(true);

        service.regenerateScheduleForReprocessing(loan, generatorDTO);

        verify(loanMapper).regenerateScheduleModel(generatorDTO, loan);
        verify(loanSchedule).updateLoanSchedule(loan, scheduleModel);
        verify(loanTransactionProcessingService, never()).getRecalculatedSchedule(any(), any());
    }

    @Test
    void progressiveChargedOffLoanIsRegeneratedFromItsTerms() {
        when(loan.isChargedOff()).thenReturn(true);

        service.regenerateScheduleForReprocessing(loan, generatorDTO);

        verify(loanMapper).regenerateScheduleModel(generatorDTO, loan);
        verify(loanTransactionProcessingService, never()).getRecalculatedSchedule(any(), any());
    }

    @Test
    void cumulativeNonPerformingLoanKeepsTheInterestRecalculationVariant() {
        when(loan.isProgressiveSchedule()).thenReturn(false);
        when(loan.isNpa()).thenReturn(true);

        service.regenerateScheduleForReprocessing(loan, generatorDTO);

        verify(loanTransactionProcessingService).getRecalculatedSchedule(generatorDTO, loan);
        verify(loanMapper, never()).regenerateScheduleModel(any(), any());
    }

    /**
     * A fee settled by payments and waivers counts as waived. The installment charges of an installment fee must still
     * be made anew for the regenerated installments, or the re-ages replayed over them find no installment fee to take
     * over.
     */
    @Test
    void waivedInstallmentFeeOfProgressiveLoanIsRecalculated() {
        LoanCharge installmentFee = waivedCharge(true);

        service.regenerateRepaymentSchedule(loan, generatorDTO);

        verify(loanChargeService).recalculateLoanCharge(eq(loan), eq(installmentFee), anyInt());
    }

    @Test
    void waivedChargeOtherThanInstallmentFeeIsNotRecalculated() {
        waivedCharge(false);

        service.regenerateRepaymentSchedule(loan, generatorDTO);

        verify(loanChargeService, never()).recalculateLoanCharge(any(), any(), anyInt());
    }

    @Test
    void waivedInstallmentFeeOfCumulativeLoanIsNotRecalculated() {
        when(loan.isProgressiveSchedule()).thenReturn(false);
        waivedCharge(true);

        service.regenerateRepaymentSchedule(loan, generatorDTO);

        verify(loanChargeService, never()).recalculateLoanCharge(any(), any(), anyInt());
    }

    @Test
    void disbursedCumulativeLoanWithoutInterestRecalculationGetsTheRecalculationDate() {
        givenCumulativeLoan(false, true);

        service.regenerateRepaymentSchedule(loan, generatorDTO);

        verify(loan).setInterestRecalculatedOn(BUSINESS_DATE);
    }

    /**
     * The next recalculation keeps the installments before the date. The date must not change when the schedule goes
     * back to the loan terms.
     */
    @Test
    void cumulativeLoanWithInterestRecalculationKeepsTheRecalculationDate() {
        givenCumulativeLoan(true, true);

        service.regenerateRepaymentSchedule(loan, generatorDTO);

        verify(loan, never()).setInterestRecalculatedOn(any());
    }

    @Test
    void loanWithoutDisbursementDoesNotGetTheRecalculationDate() {
        givenCumulativeLoan(false, false);

        service.regenerateRepaymentSchedule(loan, generatorDTO);

        verify(loan, never()).setInterestRecalculatedOn(any());
    }

    private void givenCumulativeLoan(boolean interestRecalculation, boolean disbursed) {
        when(loan.isProgressiveSchedule()).thenReturn(false);
        when(loan.isCumulativeSchedule()).thenReturn(true);
        when(loan.isInterestBearingAndInterestRecalculationEnabled()).thenReturn(interestRecalculation);
        when(loan.isDisbursed()).thenReturn(disbursed);
    }

    private LoanCharge waivedCharge(boolean installmentFee) {
        LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanCharge.isWaived()).thenReturn(true);
        when(loanCharge.isInstalmentFee()).thenReturn(installmentFee);
        when(loan.getActiveCharges()).thenReturn(Set.of(loanCharge));
        return loanCharge;
    }
}
