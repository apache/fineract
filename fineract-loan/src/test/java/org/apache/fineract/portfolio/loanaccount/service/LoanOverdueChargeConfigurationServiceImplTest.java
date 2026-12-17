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
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeConfiguration;
import org.apache.fineract.portfolio.charge.domain.ChargePaymentMode;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshot;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshotRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Uses real {@link Charge}/{@link LoanOverdueChargeSnapshot} instances rather than mocks: {@link ChargeConfiguration}
 * is implemented partly through default interface methods (e.g. {@code getChargeId()}), which Mockito does not compute
 * from a mock's other stubbed methods — a mock of either class would make those methods return meaningless defaults (0,
 * false) regardless of what else is stubbed.
 */
class LoanOverdueChargeConfigurationServiceImplTest {

    private static final Long LOAN_ID = 1L;

    private final LoanOverdueChargeSnapshotRepository repository = mock(LoanOverdueChargeSnapshotRepository.class);
    private final LoanOverdueChargeConfigurationServiceImpl service = new LoanOverdueChargeConfigurationServiceImpl(repository);

    @Test
    void whenTheLoanHasASnapshot_resolvesFromTheSnapshotOnly_ignoringTheProduct() {
        final Charge snapshottedCharge = overdueCharge(10L, true);
        final LoanOverdueChargeSnapshot snapshotRow = LoanOverdueChargeSnapshot.from(mock(Loan.class), snapshottedCharge);
        when(repository.findByLoanIdOrderByIdAsc(LOAN_ID)).thenReturn(List.of(snapshotRow));

        final Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.getOverdueChargeSnapshotDate()).thenReturn(LocalDate.of(2026, 1, 1));
        // a penalty added to the product after disbursement must not be picked up
        final LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getCharges()).thenReturn(List.of(overdueCharge(20L, true)));
        when(loan.getLoanProduct()).thenReturn(loanProduct);

        final List<ChargeConfiguration> configurations = service.resolveOverdueChargeConfigurations(loan);

        assertThat(configurations).containsExactly(snapshotRow);
    }

    @Test
    void whenTheLoanHasNoSnapshot_fallsBackToTheProductsActiveOverdueLoanCharges() {
        final Loan loan = mock(Loan.class);
        when(loan.getOverdueChargeSnapshotDate()).thenReturn(null);
        final Charge activeOverdueCharge = overdueCharge(10L, true);
        final Charge inactiveOverdueCharge = overdueCharge(15L, false);
        final LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getCharges()).thenReturn(List.of(activeOverdueCharge, inactiveOverdueCharge));
        when(loan.getLoanProduct()).thenReturn(loanProduct);

        final List<ChargeConfiguration> configurations = service.resolveOverdueChargeConfigurations(loan);

        assertThat(configurations).containsExactly(activeOverdueCharge);
    }

    @Test
    void resolveOverdueChargeConfigurationsByChargeId_keysByChargeId() {
        final Loan loan = mock(Loan.class);
        when(loan.getOverdueChargeSnapshotDate()).thenReturn(null);
        final Charge charge = overdueCharge(42L, true);
        final LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getCharges()).thenReturn(List.of(charge));
        when(loan.getLoanProduct()).thenReturn(loanProduct);

        final var byChargeId = service.resolveOverdueChargeConfigurationsByChargeId(loan);

        assertThat(byChargeId).containsOnlyKeys(42L);
        assertThat(byChargeId.get(42L)).isEqualTo(charge);
    }

    private static Charge overdueCharge(final Long id, final boolean active) {
        final Charge charge = new Charge("overdue penalty", BigDecimal.TEN, "USD", ChargeAppliesTo.LOAN, ChargeTimeType.OVERDUE_INSTALLMENT,
                ChargeCalculationType.FLAT, true, active, ChargePaymentMode.REGULAR, null, null, null, null, null, false, null, null, null,
                null, null, false, null);
        ReflectionTestUtils.setField(charge, "id", id);
        return charge;
    }
}
