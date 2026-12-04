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
package org.apache.fineract.portfolio.workingcapitalloan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * A chargeback is paid back by the overpayment first; only the rest becomes principal owed again. The paid columns are
 * never touched, so the charged-back repayment keeps counting as paid.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanBalanceChargebackTest {

    private static final int HALF_UP_ROUNDING_MODE = 4;

    @Mock
    private WorkingCapitalLoan loan;

    private WorkingCapitalLoanBalance balance;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("default", HALF_UP_ROUNDING_MODE);
        balance = WorkingCapitalLoanBalance.createFor(loan);
        balance.setPrincipal(new BigDecimal("1000"));
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("default");
        ThreadLocalContextUtil.reset();
    }

    @Test
    void chargebackOnAnActiveLoanIsAllPrincipal() {
        balance.setPrincipalPaid(new BigDecimal("400"));

        final BigDecimal overpaymentUsed = balance.applyChargeback(new BigDecimal("150"));

        assertThat(overpaymentUsed).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getPrincipalChargedBack()).isEqualByComparingTo(new BigDecimal("150"));
        assertThat(balance.getPrincipalPaid()).isEqualByComparingTo(new BigDecimal("400"));
        assertThat(balance.getTotalPrincipalDue()).isEqualByComparingTo(new BigDecimal("1150"));
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo(new BigDecimal("750"));
        assertThat(balance.getTotalOutstanding()).isEqualByComparingTo(new BigDecimal("750"));
    }

    @Test
    void overpaymentPaysTheChargebackBackFirst() {
        balance.setPrincipalPaid(new BigDecimal("1000"));
        balance.setOverpaymentAmount(new BigDecimal("50"));

        final BigDecimal overpaymentUsed = balance.applyChargeback(new BigDecimal("120"));

        assertThat(overpaymentUsed).isEqualByComparingTo(new BigDecimal("50"));
        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getPrincipalChargedBack()).isEqualByComparingTo(new BigDecimal("70"));
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo(new BigDecimal("70"));
    }

    @Test
    void chargebackFullyCoveredByTheOverpaymentOwesNoPrincipal() {
        balance.setPrincipalPaid(new BigDecimal("1000"));
        balance.setOverpaymentAmount(new BigDecimal("200"));

        final BigDecimal overpaymentUsed = balance.applyChargeback(new BigDecimal("120"));

        assertThat(overpaymentUsed).isEqualByComparingTo(new BigDecimal("120"));
        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo(new BigDecimal("80"));
        assertThat(balance.getPrincipalChargedBack()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void undoRestoresThePriorState() {
        balance.setPrincipalPaid(new BigDecimal("1000"));
        balance.setOverpaymentAmount(new BigDecimal("50"));
        final BigDecimal overpaymentUsed = balance.applyChargeback(new BigDecimal("120"));

        balance.undoChargeback(new BigDecimal("120").subtract(overpaymentUsed), overpaymentUsed);

        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo(new BigDecimal("50"));
        assertThat(balance.getPrincipalChargedBack()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void chargedBackPrincipalCountsInTheExpectedRepayment() {
        balance.setPrincipalAdjustment(new BigDecimal("10"));
        balance.applyChargeback(new BigDecimal("30"));

        assertThat(balance.getTotalExpectedRepayment()).isEqualByComparingTo(new BigDecimal("1040"));
    }
}
