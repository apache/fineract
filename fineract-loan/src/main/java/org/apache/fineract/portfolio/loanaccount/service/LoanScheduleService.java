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

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionDateCalculator;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanScheduleDTO;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanDateCalculator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanInterestRecalculationCalculator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModel;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanMapper;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;

@RequiredArgsConstructor
public class LoanScheduleService {

    protected final LoanChargeService loanChargeService;
    protected final ReprocessLoanTransactionsService reprocessLoanTransactionsService;
    protected final LoanMapper loanMapper;
    protected final LoanTransactionProcessingService loanTransactionProcessingService;
    protected final LoanScheduleComponent loanSchedule;
    protected final LoanTransactionRepository loanTransactionRepository;
    protected final ILoanUtilService loanUtilService;

    /**
     * Ability to regenerate the repayment schedule based on the loans current details/state.
     *
     * <p>
     * For a disbursed cumulative loan without interest recalculation, this is the only calculation of the interest, so
     * the loan gets the date of it. A cumulative loan with interest recalculation does not get the date here: its
     * schedule goes back to the loan terms, and the next recalculation keeps the installments before that date. A
     * progressive loan gets the date when its transactions are processed, see {@link ReprocessLoanTransactionsService}.
     */
    public void regenerateRepaymentSchedule(final Loan loan, final ScheduleGeneratorDTO scheduleGeneratorDTO) {
        final LoanScheduleModel loanScheduleModel = loanMapper.regenerateScheduleModel(scheduleGeneratorDTO, loan);
        if (loanScheduleModel == null) {
            return;
        }
        loanSchedule.updateLoanSchedule(loan, loanScheduleModel);
        final Set<LoanCharge> charges = loan.getActiveCharges();
        for (final LoanCharge loanCharge : charges) {
            if (!loanCharge.isWaived() || isInstallmentFeeOfProgressiveLoan(loan, loanCharge)) {
                loanChargeService.recalculateLoanCharge(loan, loanCharge, scheduleGeneratorDTO.getPenaltyWaitPeriod());
            }
        }
        if (loan.isCumulativeSchedule() && !loan.isInterestBearingAndInterestRecalculationEnabled() && loan.isDisbursed()) {
            loan.setInterestRecalculatedOn(DateUtils.getBusinessLocalDate());
        }
    }

    /**
     * An installment fee of a progressive loan is recalculated even when it is waived: a fee settled by payments and
     * waivers counts as waived, and its installment charges must be made anew for the regenerated installments, or the
     * installments lose the fee and the replay finds none to take over. The waivers are applied again on the
     * installment charges made anew, see {@link LoanChargeService#updateInstallmentCharges(LoanCharge)}.
     */
    private static boolean isInstallmentFeeOfProgressiveLoan(final Loan loan, final LoanCharge loanCharge) {
        return loan.isProgressiveSchedule() && loanCharge.isInstalmentFee();
    }

    public void regenerateScheduleWithReprocessingTransactions(final Loan loan, final ScheduleGeneratorDTO generatorDTO) {
        regenerateScheduleForReprocessing(loan, generatorDTO);
        reprocessLoanTransactionsService.reprocessTransactions(loan);
    }

    /**
     * Regenerates the repayment schedule from the loan terms, as the base that the transactions are then replayed over.
     * Replaying over the installments as they are stored is not enough once a transaction such as a re-age has reshaped
     * them, because the replay drops the installments that such transactions created and expects the regular ones to be
     * there.
     *
     * <p>
     * The interest recalculation variant leaves the schedule of a non performing loan as it is (see
     * {@link LoanTransactionProcessingService#getRecalculatedSchedule}), so a progressive loan that is a non performing
     * asset is regenerated from its terms the way a charged-off one is.
     */
    public void regenerateScheduleForReprocessing(final Loan loan, final ScheduleGeneratorDTO generatorDTO) {
        if (LoanInterestRecalculationCalculator.isInterestBearingAndInterestRecalculationEnabled(
                loan.getLoanRepaymentScheduleDetail().getAnnualNominalInterestRate(), loan.isProgressiveSchedule(),
                loan.getLoanTermVariations(), loan.isInterestRecalculationEnabled()) && !loan.isChargedOff()
                && !(loan.isNpa() && loan.isProgressiveSchedule())) {
            regenerateRepaymentScheduleWithInterestRecalculation(loan, generatorDTO);
        } else {
            regenerateRepaymentSchedule(loan, generatorDTO);
        }
    }

    public void recalculateScheduleFromLastTransaction(final Loan loan, final ScheduleGeneratorDTO generatorDTO,
            final List<Long> existingTransactionIds, final List<Long> existingReversedTransactionIds) {
        recalculateScheduleFromLastTransaction(loan, generatorDTO, existingTransactionIds, existingReversedTransactionIds, false);
    }

    public void recalculateScheduleFromLastTransaction(final Loan loan, final ScheduleGeneratorDTO generatorDTO,
            final List<Long> existingTransactionIds, final List<Long> existingReversedTransactionIds, boolean skipTransactionIdCollecting) {
        if (!skipTransactionIdCollecting) {
            existingTransactionIds.addAll(loanTransactionRepository.findTransactionIdsByLoan(loan));
            existingReversedTransactionIds.addAll(loanTransactionRepository.findReversedTransactionIdsByLoan(loan));
        }
        if (!loan.isProgressiveSchedule()) {
            if (LoanInterestRecalculationCalculator.isInterestBearingAndInterestRecalculationEnabled(
                    loan.getLoanRepaymentScheduleDetail().getAnnualNominalInterestRate(), loan.isProgressiveSchedule(),
                    loan.getLoanTermVariations(), loan.isInterestRecalculationEnabled()) && !loan.isChargedOff()) {
                regenerateRepaymentScheduleWithInterestRecalculation(loan, generatorDTO);
            } else {
                regenerateRepaymentSchedule(loan, generatorDTO);
            }
            reprocessLoanTransactionsService.reprocessTransactions(loan);
        } else {
            reprocessLoanTransactionsService.updateModel(loan);
        }

    }

    public void regenerateRepaymentScheduleWithInterestRecalculation(final Loan loan, final ScheduleGeneratorDTO generatorDTO) {
        final LocalDate lastTransactionDate = LoanTransactionDateCalculator.calculateLastUserTransactionDate(loan.getDisbursementDate(),
                loan.getLoanTransactions());
        final LoanScheduleDTO loanScheduleDTO = loanTransactionProcessingService.getRecalculatedSchedule(generatorDTO, loan);
        if (loanScheduleDTO == null) {
            return;
        }
        // Either the installments got recalculated or the model
        if (loanScheduleDTO.getInstallments() != null) {
            loanSchedule.updateLoanSchedule(loan, loanScheduleDTO.getInstallments());
        } else {
            loanSchedule.updateLoanSchedule(loan, loanScheduleDTO.getLoanScheduleModel());
        }
        loan.setInterestRecalculatedOn(DateUtils.getBusinessLocalDate());
        final LocalDate lastRepaymentDate = LoanDateCalculator.calculateLastRepaymentPeriodDueDate(loan.getDisbursementDate(),
                loan.getRepaymentScheduleInstallments(), true);
        final Set<LoanCharge> charges = loan.getActiveCharges();
        for (final LoanCharge loanCharge : charges) {
            if (!loanCharge.isDueAtDisbursement()) {
                loanChargeService.updateOverdueScheduleInstallment(loan, loanCharge);
                if (loanCharge.getDueLocalDate() == null || (!DateUtils.isBefore(lastRepaymentDate, loanCharge.getDueLocalDate())
                        || loan.getLoanProductRelatedDetail().getLoanScheduleType().equals(LoanScheduleType.PROGRESSIVE))) {
                    if ((loanCharge.isInstalmentFee() || !loanCharge.isWaived()) && (loanCharge.getDueLocalDate() == null
                            || !DateUtils.isAfter(lastTransactionDate, loanCharge.getDueLocalDate()))) {
                        loanChargeService.recalculateLoanCharge(loan, loanCharge, generatorDTO.getPenaltyWaitPeriod());
                        loanCharge.updateWaivedAmount(loan.getCurrency());
                    }
                } else {
                    loanCharge.setActive(false);
                }
            }
        }
    }

    public void handleRegenerateRepaymentScheduleWithInterestRecalculation(final Loan loan, final ScheduleGeneratorDTO generatorDTO) {
        regenerateRepaymentScheduleWithInterestRecalculation(loan, generatorDTO);
        reprocessLoanTransactionsService.reprocessTransactions(loan);
    }

    public void regenerateScheduleWithReprocessingTransactions(Loan loan) {
        ScheduleGeneratorDTO generatorDTO = loanUtilService.buildScheduleGeneratorDTO(loan, null);
        regenerateScheduleWithReprocessingTransactions(loan, generatorDTO);
    }

    public void regenerateRepaymentSchedule(final Loan loan) {
        ScheduleGeneratorDTO generatorDTO = loanUtilService.buildScheduleGeneratorDTO(loan, null);
        regenerateRepaymentSchedule(loan, generatorDTO);
    }
}
