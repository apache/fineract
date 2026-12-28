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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshotRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LoanOverdueChargeSnapshotServiceTest {

    private static final LocalDate DISBURSEMENT_DATE = LocalDate.of(2026, 1, 15);

    private final LoanOverdueChargeSnapshotRepository repository = mock(LoanOverdueChargeSnapshotRepository.class);
    private final LoanOverdueChargeSnapshotService service = new LoanOverdueChargeSnapshotService(repository);

    @Test
    void createSnapshotForFirstDisbursement_copiesOnlyTheProductsOverdueInstallmentLoanCharges() {
        final Charge overdueCharge = chargeOf(ChargeTimeType.OVERDUE_INSTALLMENT, ChargeAppliesTo.LOAN, 10L);
        final Charge disbursementCharge = chargeOf(ChargeTimeType.DISBURSEMENT, ChargeAppliesTo.LOAN, 20L);
        final Charge overdueSavingsCharge = chargeOf(ChargeTimeType.OVERDUE_INSTALLMENT, ChargeAppliesTo.SAVINGS, 30L);

        final Loan loan = givenLoanOnProductWithCharges(overdueCharge, disbursementCharge, overdueSavingsCharge);

        service.createSnapshotForFirstDisbursement(loan, DISBURSEMENT_DATE);

        @SuppressWarnings("unchecked")
        final ArgumentCaptor<List<org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshot>> captor = ArgumentCaptor
                .forClass(List.class);
        verify(repository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getCharge()).isEqualTo(overdueCharge);
        assertThat(captor.getValue().get(0).getLoan()).isEqualTo(loan);

        verify(loan).setOverdueChargeSnapshotDate(DISBURSEMENT_DATE);
    }

    @Test
    void createSnapshotForFirstDisbursement_skipsInactiveAndDeletedOverdueCharges() {
        final Charge activeOverdueCharge = chargeOf(ChargeTimeType.OVERDUE_INSTALLMENT, ChargeAppliesTo.LOAN, 10L);
        final Charge inactiveOverdueCharge = chargeOf(ChargeTimeType.OVERDUE_INSTALLMENT, ChargeAppliesTo.LOAN, 20L);
        when(inactiveOverdueCharge.isActive()).thenReturn(false);
        final Charge deletedOverdueCharge = chargeOf(ChargeTimeType.OVERDUE_INSTALLMENT, ChargeAppliesTo.LOAN, 30L);
        when(deletedOverdueCharge.isDeleted()).thenReturn(true);

        final Loan loan = givenLoanOnProductWithCharges(activeOverdueCharge, inactiveOverdueCharge, deletedOverdueCharge);

        service.createSnapshotForFirstDisbursement(loan, DISBURSEMENT_DATE);

        @SuppressWarnings("unchecked")
        final ArgumentCaptor<List<org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshot>> captor = ArgumentCaptor
                .forClass(List.class);
        verify(repository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getCharge()).isEqualTo(activeOverdueCharge);

        verify(loan).setOverdueChargeSnapshotDate(DISBURSEMENT_DATE);
    }

    @Test
    void createSnapshotForFirstDisbursement_withNoOverdueCharges_stillStampsTheSnapshotDate() {
        final Charge disbursementCharge = chargeOf(ChargeTimeType.DISBURSEMENT, ChargeAppliesTo.LOAN, 20L);
        final Loan loan = givenLoanOnProductWithCharges(disbursementCharge);

        service.createSnapshotForFirstDisbursement(loan, DISBURSEMENT_DATE);

        verify(repository, never()).saveAll(anyList());
        verify(loan).setOverdueChargeSnapshotDate(DISBURSEMENT_DATE);
    }

    @Test
    void createSnapshotForFirstDisbursement_whenALoanAlreadyHasASnapshot_doesNothing() {
        final Loan loan = mock(Loan.class);
        when(loan.getOverdueChargeSnapshotDate()).thenReturn(LocalDate.of(2025, 1, 1));

        service.createSnapshotForFirstDisbursement(loan, DISBURSEMENT_DATE);

        verify(repository, never()).saveAll(anyList());
        verify(loan, never()).setOverdueChargeSnapshotDate(DISBURSEMENT_DATE);
    }

    @Test
    void deleteSnapshot_removesTheRowsAndClearsTheSnapshotDate() {
        final Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(1L);

        service.deleteSnapshot(loan);

        verify(repository).deleteByLoanId(1L);
        verify(loan).setOverdueChargeSnapshotDate(null);
    }

    private static Loan givenLoanOnProductWithCharges(final Charge... charges) {
        final LoanProduct loanProduct = mock(LoanProduct.class);
        when(loanProduct.getCharges()).thenReturn(List.of(charges));
        final Loan loan = mock(Loan.class);
        when(loan.getOverdueChargeSnapshotDate()).thenReturn(null);
        when(loan.getLoanProduct()).thenReturn(loanProduct);
        return loan;
    }

    private static Charge chargeOf(final ChargeTimeType chargeTimeType, final ChargeAppliesTo chargeAppliesTo, final Long id) {
        final Charge charge = mock(Charge.class);
        when(charge.getChargeTimeType()).thenReturn(chargeTimeType.getValue());
        when(charge.isLoanCharge()).thenReturn(chargeAppliesTo == ChargeAppliesTo.LOAN);
        when(charge.getId()).thenReturn(id);
        when(charge.getAmount()).thenReturn(java.math.BigDecimal.TEN);
        when(charge.isActive()).thenReturn(true);
        return charge;
    }
}
