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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;

public final class LoanScheduleDerivationCalculator {

    private LoanScheduleDerivationCalculator() {}

    public static BigDecimal retrieveLastEmiAmount(final BigDecimal fixedEmiAmount, final LocalDate disbursementDate,
            final List<LoanTermVariations> loanTermVariations) {
        BigDecimal emiAmount = fixedEmiAmount;
        LocalDate startDate = disbursementDate;
        for (LoanTermVariations loanTermVariation : loanTermVariations) {
            if (loanTermVariation.getTermType().isEMIAmountVariation()
                    && !DateUtils.isAfter(startDate, loanTermVariation.getTermApplicableFrom())) {
                startDate = loanTermVariation.getTermApplicableFrom();
                emiAmount = loanTermVariation.getTermValue();
            }
        }
        return emiAmount;
    }

    public static LocalDate calculateNextPossibleRepaymentDateForRescheduling(final List<LoanDisbursementDetails> loanDisbursementDetails,
            final List<LoanRepaymentScheduleInstallment> installments) {
        LocalDate nextRepaymentDate = DateUtils.getBusinessLocalDate();
        for (LoanDisbursementDetails loanDisbursementDetail : loanDisbursementDetails) {
            if (loanDisbursementDetail.actualDisbursementDate() == null) {
                for (final LoanRepaymentScheduleInstallment installment : installments) {
                    if (!DateUtils.isBefore(installment.getDueDate(), loanDisbursementDetail.expectedDisbursementDateAsLocalDate())
                            && installment.isNotFullyPaidOff()) {
                        nextRepaymentDate = installment.getDueDate();
                        break;
                    }
                }
                break;
            }
        }
        return nextRepaymentDate;
    }
}
