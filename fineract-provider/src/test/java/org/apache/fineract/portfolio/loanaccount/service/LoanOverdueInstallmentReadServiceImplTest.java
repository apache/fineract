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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.charge.domain.ChargeConfiguration;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class LoanOverdueInstallmentReadServiceImplTest {

    private static final Long LOAN_ID = 1L;
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 20);

    private final ConfigurationDomainService configurationDomainService = mock(ConfigurationDomainService.class);
    private final LoanOverdueChargeConfigurationService loanOverdueChargeConfigurationService = mock(
            LoanOverdueChargeConfigurationService.class);
    private final LoanOverdueInstallmentReadServiceImpl service = new LoanOverdueInstallmentReadServiceImpl(configurationDomainService,
            loanOverdueChargeConfigurationService);

    private MockedStatic<DateUtils> mockedDateUtils;

    @BeforeEach
    void setUp() {
        mockedDateUtils = mockStatic(DateUtils.class);
        mockedDateUtils.when(DateUtils::getBusinessLocalDate).thenReturn(BUSINESS_DATE);
    }

    @AfterEach
    void tearDown() {
        mockedDateUtils.close();
    }

    @Test
    void closedLoan_returnsNothing() {
        final Loan loan = mock(Loan.class);
        when(loan.isOpen()).thenReturn(false);

        assertThat(service.retrieveAllOverdueInstallmentsForLoan(loan)).isEmpty();
    }

    @Test
    void loanWithNoOverdueChargeConfiguration_returnsNothing() {
        final Loan loan = mock(Loan.class);
        when(loan.isOpen()).thenReturn(true);
        when(loanOverdueChargeConfigurationService.resolveOverdueChargeConfigurations(loan)).thenReturn(List.of());

        assertThat(service.retrieveAllOverdueInstallmentsForLoan(loan)).isEmpty();
    }

    @Test
    void overdueInstallment_producesOneRowPerConfiguredOverdueCharge() {
        when(configurationDomainService.retrievePenaltyWaitPeriod()).thenReturn(1L);
        when(configurationDomainService.isBackdatePenaltiesEnabled()).thenReturn(true);

        final ChargeConfiguration firstCharge = mock(ChargeConfiguration.class);
        when(firstCharge.getChargeId()).thenReturn(10L);
        when(firstCharge.getAmount()).thenReturn(BigDecimal.TEN);
        final ChargeConfiguration secondCharge = mock(ChargeConfiguration.class);
        when(secondCharge.getChargeId()).thenReturn(20L);
        when(secondCharge.getAmount()).thenReturn(BigDecimal.ONE);

        final Loan loan = mock(Loan.class);
        when(loan.isOpen()).thenReturn(true);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loanOverdueChargeConfigurationService.resolveOverdueChargeConfigurations(loan))
                .thenReturn(List.of(firstCharge, secondCharge));

        final MonetaryCurrency currency = mock(MonetaryCurrency.class);
        when(loan.getCurrency()).thenReturn(currency);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.isObligationsMet()).thenReturn(false);
        when(installment.isRecalculatedInterestComponent()).thenReturn(false);
        when(installment.isOverdueOn(BUSINESS_DATE.minusDays(1).plusDays(1))).thenReturn(true);
        when(installment.getDueDate()).thenReturn(BUSINESS_DATE.minusDays(1));
        when(installment.getInstallmentNumber()).thenReturn(3);
        when(installment.getPrincipalOutstanding(currency)).thenReturn(mock(Money.class));
        when(installment.getInterestOutstanding(currency)).thenReturn(mock(Money.class));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        final var overdueRows = service.retrieveAllOverdueInstallmentsForLoan(loan);

        assertThat(overdueRows).hasSize(2);
        assertThat(overdueRows).extracting("chargeId", "amount").containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(10L, BigDecimal.TEN), org.assertj.core.groups.Tuple.tuple(20L, BigDecimal.ONE));
    }

    @Test
    void installmentNotYetOverdue_isSkipped() {
        when(configurationDomainService.retrievePenaltyWaitPeriod()).thenReturn(1L);
        when(configurationDomainService.isBackdatePenaltiesEnabled()).thenReturn(true);

        final ChargeConfiguration charge = mock(ChargeConfiguration.class);
        final Loan loan = mock(Loan.class);
        when(loan.isOpen()).thenReturn(true);
        when(loanOverdueChargeConfigurationService.resolveOverdueChargeConfigurations(loan)).thenReturn(List.of(charge));

        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.isObligationsMet()).thenReturn(false);
        when(installment.isRecalculatedInterestComponent()).thenReturn(false);
        when(installment.isOverdueOn(BUSINESS_DATE.minusDays(1).plusDays(1))).thenReturn(false);
        when(installment.getDueDate()).thenReturn(BUSINESS_DATE);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));

        assertThat(service.retrieveAllOverdueInstallmentsForLoan(loan)).isEmpty();
    }
}
