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
import java.util.List;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationPlan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The split of a chargeback on the balance. The paid columns are never touched, so the charged-back repayment keeps
 * counting as paid.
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
    void chargedBackPrincipalIsOwedAgainAndThePaidPrincipalStays() {
        balance.setPrincipalPaid(new BigDecimal("400"));

        balance.applyChargeback(split("150", "0", "0", "0"));

        assertThat(balance.getPrincipalChargedBack()).isEqualByComparingTo("150");
        assertThat(balance.getPrincipalPaid()).isEqualByComparingTo("400");
        assertThat(balance.getTotalPrincipalDue()).isEqualByComparingTo("1150");
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo("750");
        assertThat(balance.getTotalOutstanding()).isEqualByComparingTo("750");
        assertThat(balance.hasChargedBackCharges()).isFalse();
    }

    @Test
    void chargedBackFeeAndPenaltyAreOwedAgainAndTheReplayResetRemovesThem() {
        balance.setFee(new BigDecimal("30"));
        balance.setFeePaid(new BigDecimal("30"));
        balance.setPenalty(new BigDecimal("5"));
        balance.setPenaltyPaid(new BigDecimal("5"));

        balance.applyChargeback(split("50", "10", "5", "0"));

        assertThat(balance.hasChargedBackCharges()).isTrue();
        assertThat(balance.getFee()).isEqualByComparingTo("40");
        assertThat(balance.getFeeChargedBack()).isEqualByComparingTo("10");
        assertThat(balance.getFeeOutstanding()).isEqualByComparingTo("10");
        assertThat(balance.getPenaltyChargedBack()).isEqualByComparingTo("5");
        assertThat(balance.getPenaltyOutstanding()).isEqualByComparingTo("5");
        assertThat(balance.getTotalOutstanding()).isEqualByComparingTo("1065");

        balance.resetChargebacks();

        assertThat(balance.hasChargedBackCharges()).isFalse();
        assertThat(balance.getFee()).isEqualByComparingTo("30");
        assertThat(balance.getPenalty()).isEqualByComparingTo("5");
        assertThat(balance.getTotalOutstanding()).isEqualByComparingTo("1000");
    }

    @Test
    void overpaymentPortionUsesTheOverpaymentAndUndoRestoresIt() {
        balance.setPrincipalPaid(new BigDecimal("1000"));
        balance.setOverpaymentAmount(new BigDecimal("50"));

        balance.applyChargeback(split("70", "0", "0", "50"));

        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo("0");
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo("70");

        balance.undoChargeback(new BigDecimal("70"), new BigDecimal("50"));

        assertThat(balance.getOverpaymentAmount()).isEqualByComparingTo("50");
        assertThat(balance.getPrincipalChargedBack()).isEqualByComparingTo("0");
        assertThat(balance.getPrincipalOutstanding()).isEqualByComparingTo("0");
    }

    @Test
    void chargedBackPrincipalCountsInTheExpectedRepayment() {
        balance.setPrincipalAdjustment(new BigDecimal("10"));
        balance.applyChargeback(split("30", "0", "0", "0"));

        assertThat(balance.getTotalExpectedRepayment()).isEqualByComparingTo("1040");
    }

    private static WorkingCapitalLoanAllocationPlan split(final String principal, final String fee, final String penalty,
            final String overpayment) {
        return new WorkingCapitalLoanAllocationPlan(new BigDecimal(principal), new BigDecimal(fee), new BigDecimal(penalty),
                new BigDecimal(overpayment), List.of());
    }
}
