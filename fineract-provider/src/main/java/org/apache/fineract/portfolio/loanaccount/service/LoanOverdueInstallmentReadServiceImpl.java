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

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.charge.domain.ChargeConfiguration;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.OverdueLoanScheduleData;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanOverdueInstallmentReadServiceImpl implements LoanOverdueInstallmentReadService {

    private final ConfigurationDomainService configurationDomainService;
    private final LoanOverdueChargeConfigurationService loanOverdueChargeConfigurationService;

    @Override
    public Collection<OverdueLoanScheduleData> retrieveAllOverdueInstallmentsForLoan(final Loan loan) {
        Collection<OverdueLoanScheduleData> list = new ArrayList<>();

        if (!loan.isOpen()) {
            return list;
        }

        // the loan's own configuration (snapshot when it has one, the product's live overdue charges otherwise)
        // decides which overdue charges apply here, same as the write path (LoanOverdueChargeWritePlatformService)
        final List<ChargeConfiguration> overdueChargeConfigurations = loanOverdueChargeConfigurationService
                .resolveOverdueChargeConfigurations(loan);
        if (overdueChargeConfigurations.isEmpty()) {
            return list;
        }

        final Long penaltyWaitPeriod = configurationDomainService.retrievePenaltyWaitPeriod();
        final boolean backdatePenalties = configurationDomainService.isBackdatePenaltiesEnabled();

        for (LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            if (installment.isObligationsMet() || installment.isRecalculatedInterestComponent()) {
                continue;
            }

            boolean isPenaltyDue = installment.isOverdueOn(DateUtils.getBusinessLocalDate().minusDays(penaltyWaitPeriod).plusDays(1));
            boolean isDueToday = installment.getDueDate().equals(DateUtils.getBusinessLocalDate().minusDays(penaltyWaitPeriod));

            if (isPenaltyDue) {
                if (!backdatePenalties && !isDueToday) {
                    continue;
                }

                for (ChargeConfiguration chargeConfiguration : overdueChargeConfigurations) {
                    list.add(new OverdueLoanScheduleData(loan.getId(), chargeConfiguration.getChargeId(),
                            DateUtils.DEFAULT_DATE_FORMATTER.format(installment.getDueDate()), chargeConfiguration.getAmount(),
                            DateUtils.DEFAULT_DATE_FORMAT, Locale.ENGLISH.toLanguageTag(),
                            installment.getPrincipalOutstanding(loan.getCurrency()).getAmount(),
                            installment.getInterestOutstanding(loan.getCurrency()).getAmount(), installment.getInstallmentNumber()));
                }
            }
        }
        return list;
    }
}
