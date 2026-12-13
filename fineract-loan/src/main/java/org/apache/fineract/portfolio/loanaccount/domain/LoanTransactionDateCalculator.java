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
package org.apache.fineract.portfolio.loanaccount.domain;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.DateUtils;

public final class LoanTransactionDateCalculator {

    private LoanTransactionDateCalculator() {}

    public static LocalDate calculateLastUserTransactionDate(final LocalDate disbursementDate,
            final List<LoanTransaction> loanTransactions) {
        return loanTransactions.stream().filter(LoanTransactionDateCalculator::isUserTransaction).map(LoanTransaction::getTransactionDate)
                .filter(date -> DateUtils.isBefore(disbursementDate, date)).max(LocalDate::compareTo).orElse(disbursementDate);
    }

    public static LocalDate calculateLastUserTransactionDateExcludingAmortization(final LocalDate disbursementDate,
            final List<LoanTransaction> loanTransactions) {
        return loanTransactions.stream().filter(LoanTransactionDateCalculator::isUserTransaction).filter(t -> !t.isAmortizationRelated())
                .map(LoanTransaction::getTransactionDate).filter(date -> DateUtils.isBefore(disbursementDate, date))
                .max(LocalDate::compareTo).orElse(disbursementDate);
    }

    public static boolean isAfterLastRepayment(final LoanTransaction loanTransaction, final List<LoanTransaction> loanTransactions) {
        return loanTransactions.stream() //
                .filter(t -> t.isRepaymentLikeType() && t.isNotReversed()) //
                .noneMatch(t -> DateUtils.isBefore(loanTransaction.getTransactionDate(), t.getTransactionDate()));
    }

    private static boolean isUserTransaction(final LoanTransaction transaction) {
        return !(transaction.isReversed() || transaction.isAccrualRelated() || transaction.isIncomePosting()
                || transaction.isDeferredCharge());
    }
}
