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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ChargeAccrualDateConfig;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.accounting.WorkingCapitalLoanAccountingProcessor;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionFinder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionAllocationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAccountingRuleType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** A chargeback makes a fee due again, but the income of the fee is recognized only once. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanChargeAccrualChargebackTest {

    private static final Long LOAN_ID = 1L;
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 5);

    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private WorkingCapitalLoanChargeRepository chargeRepository;
    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;
    @Mock
    private WorkingCapitalLoanTransactionAllocationRepository allocationRepository;
    @Mock
    private WorkingCapitalLoanTransactionRelationRepository relationRepository;
    @Mock
    private WorkingCapitalLoanAccountingProcessor accountingProcessor;
    @Mock
    private WorkingCapitalLoanTransactionFinder transactionFinder;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private ExternalIdFactory externalIdFactory;
    @InjectMocks
    private WorkingCapitalLoanChargeAccrualService underTest;

    private final WorkingCapitalLoan loan = new WorkingCapitalLoan();
    private final WorkingCapitalLoanCharge fee = new WorkingCapitalLoanCharge();
    @Mock
    private WorkingCapitalLoanProduct product;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        loan.setId(LOAN_ID);
        loan.setLoanProduct(product);
        when(product.getAccountingRule()).thenReturn(WorkingCapitalAccountingRuleType.ACC_DEF_REV_AM);
        when(configurationDomainService.getAccrualDateConfigForCharge()).thenReturn(ChargeAccrualDateConfig.SUBMITTED_DATE);
        when(chargeRepository.findByLoanIdAndActiveTrueOrderByDueDateAscIdAsc(LOAN_ID)).thenReturn(List.of(fee));
        fee.setAmount(BigDecimal.TEN);
        fee.setAmountPaid(BigDecimal.TEN);
        fee.setSubmittedOnDate(LocalDate.of(2026, 1, 2));
        fee.chargeBack(BigDecimal.TEN);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void aChargedBackFeeIsNotAccruedAgain() {
        accrued("10");

        underTest.processChargeAccrualsOnCOB(loan, BUSINESS_DATE);

        verify(transactionRepository, never()).saveAndFlush(any());
    }

    @Test
    void aFeeThatWasNotAccruedBeforeTheChargebackIsAccruedOnce() {
        accrued("0");

        underTest.processChargeAccrualsOnCOB(loan, BUSINESS_DATE);

        verify(transactionRepository).saveAndFlush(argThat(accrual -> BigDecimal.TEN.compareTo(accrual.getTransactionAmount()) == 0));
    }

    @Test
    void aWaiverOfTheChargedBackFeeKeepsTheRecognizedIncome() {
        accrued("10");
        fee.setAmountWaived(BigDecimal.TEN);

        underTest.processChargeAccrualsOnCOB(loan, BUSINESS_DATE);

        verify(transactionRepository, never()).saveAndFlush(any());
        verify(accountingProcessor, never()).postJournalEntries(any(), any(), any(), anyBoolean());
    }

    @ParameterizedTest(name = "accrued {0}, waived before {1}, waived {2}")
    @CsvSource({ "0, 0, 10, 10", "10, 0, 10, 0", "0, 0, 6, 6", "6, 0, 6, 4", "4, 6, 4, 0", "0, 6, 4, 4" })
    void onlyTheAmountThatDoesNotAccrueIsUnaccrued(final String accrued, final BigDecimal waivedBefore, final BigDecimal waived,
            final BigDecimal expected) {
        accrued(accrued);

        assertEquals(0, expected.compareTo(underTest.calculateUnaccruedWaivedAmount(fee, waivedBefore, waived)));
    }

    private void accrued(final String amount) {
        when(relationRepository.fetchTransactionAmountForCharge(eq(fee), eq(LoanTransactionType.ACCRUAL)))
                .thenReturn(new BigDecimal(amount));
    }
}
