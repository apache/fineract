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

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.ChangedTransactionDetail;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.LoanRepaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.MoneyHolder;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.TransactionCtx;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.ProgressiveTransactionCtx;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;

@RequiredArgsConstructor
public class LoanTransactionCtxServiceImpl implements LoanTransactionCtxService {

    private final InterestScheduleModelRepositoryWrapper interestScheduleModelRepositoryWrapper;

    @Override
    public TransactionCtx createForLatestTransaction(final Loan loan, final LoanTransaction loanTransaction,
            final LoanRepaymentScheduleTransactionProcessor transactionProcessor) {
        TransactionCtx transactionCtx;
        if (transactionProcessor instanceof AdvancedPaymentScheduleTransactionProcessor) {
            Optional<ProgressiveLoanInterestScheduleModel> savedModel = interestScheduleModelRepositoryWrapper.getSavedModel(loan,
                    loanTransaction.getTransactionDate());
            if (savedModel.isEmpty()) {
                throw new IllegalArgumentException("No saved model found for loan transaction " + loanTransaction);
            } else {

                final ProgressiveTransactionCtx progressiveTransactionCtx = new ProgressiveTransactionCtx(loan.getCurrency(),
                        loan.getRepaymentScheduleInstallments(), loan.getActiveCharges(), new MoneyHolder(loan.getTotalOverpaidAsMoney()),
                        new ChangedTransactionDetail(), savedModel.get(), loan.getActiveLoanTermVariations());
                progressiveTransactionCtx.setChargedOff(loan.isChargedOff());
                progressiveTransactionCtx.setWrittenOff(loan.isClosedWrittenOff());
                progressiveTransactionCtx.setContractTerminated(loan.isTerminatedEarly());
                transactionCtx = progressiveTransactionCtx;
            }
        } else {
            transactionCtx = new TransactionCtx(loan.getCurrency(), loan.getRepaymentScheduleInstallments(), loan.getActiveCharges(),
                    new MoneyHolder(loan.getTotalOverpaidAsMoney()), new ChangedTransactionDetail(), loan.getActiveLoanTermVariations());
        }
        return transactionCtx;
    }

    @Override
    public void updateModel(final Loan loan) {
        interestScheduleModelRepositoryWrapper.getSavedModel(loan, ThreadLocalContextUtil.getBusinessDate());
    }
}
