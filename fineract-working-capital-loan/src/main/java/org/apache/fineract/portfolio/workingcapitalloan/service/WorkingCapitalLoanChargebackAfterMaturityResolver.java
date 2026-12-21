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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.springframework.stereotype.Component;

/**
 * Finds the chargebacks of a loan that are dated after its maturity date. The stored amortization schedule is the only
 * source, so the delinquency range schedule and the breach schedule always agree on the dates.
 */
@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanChargebackAfterMaturityResolver {

    private final ProjectedAmortizationScheduleRepositoryWrapper scheduleRepositoryWrapper;

    /** The chargebacks after the maturity date, in date order. Save the amortization schedule before you call this. */
    public List<ChargebackAfterMaturity> resolve(final WorkingCapitalLoan loan) {
        return scheduleRepositoryWrapper
                .readModel(loan.getId(), MoneyHelper.getMathContext(), WorkingCapitalLoanCurrencyResolver.resolveCurrency(loan))
                .map(ProjectedAmortizationScheduleModel::chargebacksAfterMaturity).orElseGet(List::of);
    }
}
