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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargePaymentMode;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;

@RequiredArgsConstructor
public class LoanChargeService {

    protected final LoanChargeCalculationService loanChargeCalculationService;
    protected final LoanInstallmentChargeService loanInstallmentChargeService;
    protected final LoanChargePaymentService loanChargePaymentService;
    protected final LoanChargeStateService loanChargeStateService;

    public void recalculateAllCharges(final Loan loan) {
        loanChargeStateService.recalculateAllCharges(loan);
    }

    public void recalculateParticularChargesAfterTransactionOccurs(final Loan loan, final List<LoanCharge> loanCharges,
            final LocalDate transactionDate) {
        loanChargeStateService.recalculateParticularChargesAfterTransactionOccurs(loan, loanCharges, transactionDate);
    }

    public void recalculateLoanCharge(final Loan loan, final LoanCharge loanCharge, final int penaltyWaitPeriod) {
        loanChargeStateService.recalculateLoanCharge(loan, loanCharge, penaltyWaitPeriod);
    }

    public void recalculateLoanCharge(final Loan loan, final LoanCharge loanCharge, final int penaltyWaitPeriod,
            final LocalDate transactionDate) {
        loanChargeStateService.recalculateLoanCharge(loan, loanCharge, penaltyWaitPeriod, transactionDate);
    }

    public void makeChargePayment(final Loan loan, final Long chargeId, final LoanTransaction paymentTransaction,
            final Integer installmentNumber) {
        loanChargePaymentService.makeChargePayment(loan, chargeId, paymentTransaction, installmentNumber);
    }

    public LoanTransaction handleChargeAppliedTransaction(final Loan loan, final LoanCharge loanCharge,
            final LocalDate suppliedTransactionDate) {
        return loanChargePaymentService.handleChargeAppliedTransaction(loan, loanCharge, suppliedTransactionDate);
    }

    public LoanTransaction createChargeAppliedTransaction(final Loan loan, final LoanCharge loanCharge,
            final LocalDate suppliedTransactionDate) {
        return loanChargePaymentService.createChargeAppliedTransaction(loan, loanCharge, suppliedTransactionDate);
    }

    public void addLoanCharge(final Loan loan, final LoanCharge loanCharge) {
        loanChargeStateService.addLoanCharge(loan, loanCharge);
    }

    public BigDecimal calculateAmountPercentageAppliedTo(final Loan loan, final LoanCharge loanCharge) {
        return loanChargeCalculationService.calculateAmountPercentageAppliedTo(loan, loanCharge);
    }

    public void updateLoanCharges(final Loan loan, final Set<LoanCharge> loanCharges, final List<Long> chargeIdsBeforeUpdate) {
        loanChargeStateService.updateLoanCharges(loan, loanCharges, chargeIdsBeforeUpdate);
    }

    public BigDecimal calculatePerInstallmentChargeAmount(final Loan loan, final ChargeCalculationType calculationType,
            final BigDecimal percentage) {
        return loanChargeCalculationService.calculatePerInstallmentChargeAmount(loan, calculationType, percentage);
    }

    public Map<String, Object> update(final JsonCommand command, final BigDecimal amount, final LoanCharge loanCharge) {
        return loanChargeStateService.update(command, amount, loanCharge);
    }

    public void populateDerivedFields(final LoanCharge loanCharge, final BigDecimal amountPercentageAppliedTo,
            final BigDecimal chargeAmount, final Integer numberOfRepayments, final BigDecimal loanChargeAmount) {
        loanChargeStateService.populateDerivedFields(loanCharge, amountPercentageAppliedTo, chargeAmount, numberOfRepayments,
                loanChargeAmount);
    }

    public void update(final LoanCharge loanCharge, final BigDecimal amount, final LocalDate dueDate, final Integer numberOfRepayments) {
        loanChargeStateService.update(loanCharge, amount, dueDate, numberOfRepayments);
    }

    public LoanCharge create(final Loan loan, final Charge chargeDefinition, final BigDecimal loanPrincipal, final BigDecimal amount,
            final ChargeTimeType chargeTime, final ChargeCalculationType chargeCalculation, final LocalDate dueDate,
            final ChargePaymentMode chargePaymentMode, final Integer numberOfRepayments, final BigDecimal loanChargeAmount,
            final ExternalId externalId) {
        return loanChargeStateService.create(loan, chargeDefinition, loanPrincipal, amount, chargeTime, chargeCalculation, dueDate,
                chargePaymentMode, numberOfRepayments, loanChargeAmount, externalId);
    }

    public LoanCharge fetchLoanChargesById(final Loan loan, final Long id) {
        return loanChargeStateService.fetchLoanChargesById(loan, id);
    }

    public void updateOverdueScheduleInstallment(final Loan loan, final LoanCharge loanCharge) {
        loanInstallmentChargeService.updateOverdueScheduleInstallment(loan, loanCharge);
    }

    public void updateInstallmentCharges(final LoanCharge loanCharge) {
        loanInstallmentChargeService.updateInstallmentCharges(loanCharge);
    }

    public void updateInstallmentCharges(final LoanCharge loanCharge, final LocalDate transactionDate) {
        loanInstallmentChargeService.updateInstallmentCharges(loanCharge, transactionDate);
    }

    public BigDecimal calculateDownPaymentAmountBase(final Loan loan, final LoanCharge downPaymentFee) {
        return loanChargeCalculationService.calculateDownPaymentAmountBase(loan, downPaymentFee);
    }

    public BigDecimal calculateDownPaymentAmountBase(final Loan loan, final LoanDisbursementDetails tranche) {
        return loanChargeCalculationService.calculateDownPaymentAmountBase(loan, tranche);
    }

    public LoanDisbursementDetails trancheForNewDownPaymentFee(final Loan loan, final Charge chargeDefinition, final LocalDate dueDate) {
        return loanChargeStateService.trancheForNewDownPaymentFee(loan, chargeDefinition, dueDate);
    }

    public BigDecimal calculateDownPaymentAmount(final BigDecimal disbursementPrincipal, final BigDecimal downPaymentPercentage,
            final Integer installmentAmountInMultiplesOf, final MonetaryCurrency currency) {
        return loanChargeCalculationService.calculateDownPaymentAmount(disbursementPrincipal, downPaymentPercentage,
                installmentAmountInMultiplesOf, currency);
    }

    public void updateDownPaymentFee(final Loan loan, final LoanCharge downPaymentFee, final LocalDate newDueDate) {
        loanChargeStateService.updateDownPaymentFee(loan, downPaymentFee, newDueDate);
    }

    public Money downPaymentFeesForNewAutoDownPayment(final Loan loan, final LocalDate date) {
        return loanChargeStateService.downPaymentFeesForNewAutoDownPayment(loan, date);
    }

    public void removeLoanCharge(final Loan loan, final LoanCharge loanCharge) {
        loanChargeStateService.removeLoanCharge(loan, loanCharge);
    }

    public static Money calculateInstallmentChargeAmount(final MonetaryCurrency currency, final ChargeCalculationType calculationType,
            final BigDecimal percentage, final Money principal, final Money interest) {
        return LoanChargeCalculationService.calculateInstallmentChargeAmount(currency, calculationType, percentage, principal, interest);
    }
}
