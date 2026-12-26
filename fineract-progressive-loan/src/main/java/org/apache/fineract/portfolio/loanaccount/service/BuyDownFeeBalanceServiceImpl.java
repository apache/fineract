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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanBuyDownFeeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.exception.InvalidLoanTransactionTypeException;
import org.apache.fineract.portfolio.loanaccount.repository.LoanBuyDownFeeBalanceRepository;

@RequiredArgsConstructor
public class BuyDownFeeBalanceServiceImpl implements BuyDownFeeBalanceService {

    private final LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository;

    @Override
    public void reverseBuyDownFee(final Loan loan, final LoanTransaction buyDownFeeTransaction) {
        final LoanBuyDownFeeBalance buyDownFeeBalance = loanBuyDownFeeBalanceRepository
                .findByLoanIdAndLoanTransactionIdAndDeletedFalseAndClosedFalse(loan.getId(), buyDownFeeTransaction.getId());

        if (MathUtil.isGreaterThanZero(buyDownFeeBalance.getAmountAdjustment())) {
            throw new InvalidLoanTransactionTypeException("transaction", "buy.down.fee.cannot.be.reversed.when.adjusted",
                    "Buy down fee transaction cannot be reversed when non-reversed adjustment exists for it.");
        }
        buyDownFeeBalance.setDeleted(true);
        loanBuyDownFeeBalanceRepository.saveAndFlush(buyDownFeeBalance);
    }

    @Override
    public void reverseBuyDownFeeAdjustment(final LoanTransaction buyDownFeeAdjustmentTransaction) {
        final LoanBuyDownFeeBalance buyDownFeeBalance = loanBuyDownFeeBalanceRepository
                .findBalanceForAdjustment(buyDownFeeAdjustmentTransaction.getId());

        buyDownFeeBalance
                .setAmountAdjustment(buyDownFeeBalance.getAmountAdjustment().subtract(buyDownFeeAdjustmentTransaction.getAmount()));
        buyDownFeeBalance.setUnrecognizedAmount(buyDownFeeBalance.getUnrecognizedAmount().add(buyDownFeeAdjustmentTransaction.getAmount()));
    }
}
