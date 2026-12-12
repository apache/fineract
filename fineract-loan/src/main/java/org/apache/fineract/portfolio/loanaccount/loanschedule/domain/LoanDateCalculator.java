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
package org.apache.fineract.portfolio.loanaccount.loanschedule.domain;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;

public final class LoanDateCalculator {

    private LoanDateCalculator() {}

    public static LocalDate calculateLastRepaymentPeriodDueDate(final LocalDate disbursementDate,
            final List<LoanRepaymentScheduleInstallment> installments, final boolean includeRecalculatedInterestComponent) {

        LocalDate lastRepaymentDate = disbursementDate;

        for (LoanRepaymentScheduleInstallment installment : installments) {
            if ((includeRecalculatedInterestComponent || !installment.isRecalculatedInterestComponent())
                    && DateUtils.isAfter(installment.getDueDate(), lastRepaymentDate)) {
                lastRepaymentDate = installment.getDueDate();
            }
        }

        return lastRepaymentDate;
    }

    public static LocalDate calculateInterestRecalculateFromDate(final LocalDate interestRecalculatedOn, final LocalDate disbursementDate) {
        return interestRecalculatedOn == null ? disbursementDate : interestRecalculatedOn;
    }

    public static boolean isMatured(final LocalDate maturityDate, final LocalDate referenceDate) {
        return maturityDate != null && referenceDate.compareTo(maturityDate) >= 0;
    }
}
