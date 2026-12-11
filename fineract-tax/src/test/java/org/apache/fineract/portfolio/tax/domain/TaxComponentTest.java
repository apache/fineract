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
package org.apache.fineract.portfolio.tax.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.portfolio.tax.api.TaxApiConstants;
import org.junit.jupiter.api.Test;

class TaxComponentTest {

    private final GLAccount creditAccount = account(4L);

    @Test
    void movingAScheduledRateMovesTheEndOfThePreviousRate() {
        final TaxComponent taxComponent = component(LocalDate.of(2023, 1, 1));
        taxComponent.updatePercentage(BigDecimal.valueOf(7), LocalDate.of(2024, 3, 1));

        taxComponent.rescheduleStartDate(LocalDate.of(2024, 4, 1));

        assertThat(taxComponent.getStartDate()).isEqualTo(LocalDate.of(2024, 4, 1));
        assertThat(taxComponent.getTaxComponentHistories()).singleElement().satisfies(previousRate -> {
            assertThat(previousRate.getPercentage()).isEqualByComparingTo("5");
            assertThat(previousRate.startDate()).isEqualTo(LocalDate.of(2023, 1, 1));
            assertThat(previousRate.endDate()).isEqualTo(LocalDate.of(2024, 4, 1));
        });
        assertThat(taxComponent.getApplicablePercentage(LocalDate.of(2024, 3, 15))).isEqualByComparingTo("5");
        assertThat(taxComponent.getApplicablePercentage(LocalDate.of(2024, 4, 2))).isEqualByComparingTo("7");
    }

    @Test
    void movingAStartDateWithoutAPreviousRateOnlyMovesTheStartDate() {
        final TaxComponent taxComponent = component(LocalDate.of(2024, 3, 1));

        taxComponent.rescheduleStartDate(LocalDate.of(2024, 4, 1));

        assertThat(taxComponent.getStartDate()).isEqualTo(LocalDate.of(2024, 4, 1));
        assertThat(taxComponent.getTaxComponentHistories()).isEmpty();
    }

    @Test
    void reschedulingWithNullStartDateLeavesStartDateUnchanged() {
        final TaxComponent taxComponent = component(LocalDate.of(2024, 3, 1));

        taxComponent.rescheduleStartDate(null);

        assertThat(taxComponent.getStartDate()).isEqualTo(LocalDate.of(2024, 3, 1));
    }

    @Test
    void updateNameClearsEmptyStringToNull() {
        final TaxComponent taxComponent = component(LocalDate.of(2023, 1, 1));

        taxComponent.updateName("GST");
        assertThat(taxComponent.getName()).isEqualTo("GST");

        taxComponent.updateName("");
        assertThat(taxComponent.getName()).isNull();
    }

    @Test
    void updatingAnAccountReportsOnlyTheFieldsThatChanged() {
        final TaxComponent taxComponent = component(LocalDate.of(2023, 1, 1));
        final GLAccount newCreditAccount = account(9L);

        final Map<String, Object> creditChanges = taxComponent.updateCreditAccount(GLAccountType.LIABILITY.getValue(), newCreditAccount);
        final Map<String, Object> debitChanges = taxComponent.updateDebitAccount(GLAccountType.ASSET.getValue(), account(3L));

        assertThat(creditChanges).containsExactlyEntriesOf(Map.of(TaxApiConstants.creditAccountIdParamName, 9L));
        assertThat(debitChanges).containsExactlyInAnyOrderEntriesOf(Map.of(TaxApiConstants.debitAccountTypeParamName,
                GLAccountType.ASSET.getValue(), TaxApiConstants.debitAccountIdParamName, 3L));
        assertThat(taxComponent.getCreditAccount()).isSameAs(newCreditAccount);
        assertThat(taxComponent.getDebitAccountType()).isEqualTo(GLAccountType.ASSET.getValue());
    }

    private TaxComponent component(final LocalDate startDate) {
        return TaxComponent.createTaxComponent("VAT", BigDecimal.valueOf(5), null, null, GLAccountType.LIABILITY, creditAccount, startDate);
    }

    private static GLAccount account(final Long id) {
        final GLAccount account = mock(GLAccount.class);
        when(account.getId()).thenReturn(id);
        return account;
    }
}
