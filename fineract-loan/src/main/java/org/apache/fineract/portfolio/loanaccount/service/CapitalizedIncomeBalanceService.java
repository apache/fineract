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

import java.util.List;
import java.util.Map;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepaymentPeriodData;

public interface CapitalizedIncomeBalanceService {

    Money calculateCapitalizedIncome(Loan loan);

    Money calculateCapitalizedIncomeAdjustment(Loan loan);

    List<LoanTransactionRepaymentPeriodData> findRepaymentPeriodDataByLoanId(Long loanId);

    Map<Long, List<LoanTransactionRepaymentPeriodData>> findRepaymentPeriodDataByLoanIds(List<Long> loanIds);

    /**
     * Marks the balance of the given capitalized income transaction as deleted. Fails when the transaction has a
     * non-reversed adjustment.
     */
    void reverseCapitalizedIncome(Loan loan, LoanTransaction capitalizedIncomeTransaction);

    /**
     * Gives the amount of the given capitalized income adjustment transaction back to the balance it was taken from.
     */
    void reverseCapitalizedIncomeAdjustment(LoanTransaction capitalizedIncomeAdjustmentTransaction);
}
