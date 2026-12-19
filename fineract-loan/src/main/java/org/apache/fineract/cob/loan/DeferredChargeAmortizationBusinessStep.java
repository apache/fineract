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
package org.apache.fineract.cob.loan;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DeferredChargeAmortizationBusinessStep implements LoanCOBBusinessStep {

    private final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    private final LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService;

    @Transactional
    @Override
    public Loan execute(final Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization() || loan.isChargedOff()) {
            // Remaining deferred income was released on charge-off. Do not create new deferrals or amortize while
            // charged off — otherwise post-charge-off AM would credit expense without a RELATED link and undo could
            // not reverse them cleanly.
            return loan;
        }

        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, businessDate);
        loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationTillDate(loan, businessDate, true);
        return loan;
    }

    @Override
    public String getEnumStyledName() {
        return "DEFERRED_CHARGE_AMORTIZATION";
    }

    @Override
    public String getHumanReadableName() {
        return "Deferred Charge amortization";
    }
}
