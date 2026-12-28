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
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCapitalizedIncomeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepaymentPeriodData;
import org.apache.fineract.portfolio.loanaccount.exception.InvalidLoanTransactionTypeException;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;

@Slf4j
@RequiredArgsConstructor
public class CapitalizedIncomeBalanceServiceImpl implements CapitalizedIncomeBalanceService {

    protected final LoanCapitalizedIncomeBalanceRepository capitalizedIncomeBalanceRepository;

    @Override
    public Money calculateCapitalizedIncome(Loan loan) {
        BigDecimal balance = capitalizedIncomeBalanceRepository.calculateCapitalizedIncome(loan.getId());
        return Money.of(loan.getCurrency(), balance);
    }

    @Override
    public Money calculateCapitalizedIncomeAdjustment(Loan loan) {
        BigDecimal balance = capitalizedIncomeBalanceRepository.calculateCapitalizedIncomeAdjustment(loan.getId());
        return Money.of(loan.getCurrency(), balance);
    }

    @Override
    public List<LoanTransactionRepaymentPeriodData> findRepaymentPeriodDataByLoanId(Long loanId) {
        return capitalizedIncomeBalanceRepository.findRepaymentPeriodDataByLoanId(loanId);
    }

    @Override
    public Map<Long, List<LoanTransactionRepaymentPeriodData>> findRepaymentPeriodDataByLoanIds(List<Long> loanIds) {
        return capitalizedIncomeBalanceRepository.findRepaymentPeriodDataByLoanIds(loanIds);
    }

    @Override
    public void reverseCapitalizedIncome(final Loan loan, final LoanTransaction capitalizedIncomeTransaction) {
        final LoanCapitalizedIncomeBalance capitalizedIncomeBalance = capitalizedIncomeBalanceRepository
                .findByLoanIdAndLoanTransactionIdAndDeletedFalseAndClosedFalse(loan.getId(), capitalizedIncomeTransaction.getId());
        if (MathUtil.isGreaterThanZero(capitalizedIncomeBalance.getAmountAdjustment())) {
            throw new InvalidLoanTransactionTypeException("transaction", "capitalizedIncome.cannot.be.reversed.when.adjusted",
                    "Capitalized income transaction cannot be reversed when non-reversed adjustment exists for it.");
        }
        capitalizedIncomeBalance.setDeleted(true);
        capitalizedIncomeBalanceRepository.saveAndFlush(capitalizedIncomeBalance);
    }

    @Override
    public void reverseCapitalizedIncomeAdjustment(final LoanTransaction capitalizedIncomeAdjustmentTransaction) {
        final LoanCapitalizedIncomeBalance capitalizedIncomeBalance = capitalizedIncomeBalanceRepository
                .findBalanceForAdjustment(capitalizedIncomeAdjustmentTransaction.getId());

        capitalizedIncomeBalance.setAmountAdjustment(
                capitalizedIncomeBalance.getAmountAdjustment().subtract(capitalizedIncomeAdjustmentTransaction.getAmount()));
        capitalizedIncomeBalance.setUnrecognizedAmount(
                capitalizedIncomeBalance.getUnrecognizedAmount().add(capitalizedIncomeAdjustmentTransaction.getAmount()));
    }
}
