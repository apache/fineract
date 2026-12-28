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
import java.util.Optional;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.ProgressiveLoanModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;

public interface InterestScheduleModelRepositoryWrapper {

    Optional<ProgressiveLoanModel> findOneByLoanId(Long loanId);

    Optional<ProgressiveLoanModel> findOneByLoan(Loan loan);

    Optional<ProgressiveLoanInterestScheduleModel> extractModel(Optional<ProgressiveLoanModel> progressiveLoanModel);

    /**
     * Saves the model as calculated up to the current business date.
     */
    ProgressiveLoanInterestScheduleModel writeInterestScheduleModel(Loan loan, ProgressiveLoanInterestScheduleModel model);

    /**
     * Saves the model as calculated up to the given date. {@link #getSavedModel(Loan, LocalDate)} recalculates the
     * model from this date.
     */
    ProgressiveLoanInterestScheduleModel writeInterestScheduleModel(Loan loan, ProgressiveLoanInterestScheduleModel model,
            LocalDate calculatedTillDate);

    Optional<ProgressiveLoanInterestScheduleModel> readProgressiveLoanInterestScheduleModel(Long loanId, ILoanConfigurationDetails detail,
            Integer installmentAmountInMultipliesOf);

    boolean hasValidModelForDate(Long loanId, LocalDate targetDate);

    /**
     * Returns the saved model of the loan. When the saved model is older than the given date it is recalculated up to
     * that date and the loan's installments are updated with the result. Callers that only read the model must use
     * {@link #readSavedModel(Loan, LocalDate)}, which does not touch the installments.
     */
    Optional<ProgressiveLoanInterestScheduleModel> getSavedModel(Loan loan, LocalDate businessDate);

    /**
     * Same as {@link #getSavedModel(Loan, LocalDate)}, but leaves the loan's installments as they are. Use it where the
     * model is only read, for example to report amounts.
     */
    Optional<ProgressiveLoanInterestScheduleModel> readSavedModel(Loan loan, LocalDate businessDate);

    Long removeByLoanId(Long loanId);
}
