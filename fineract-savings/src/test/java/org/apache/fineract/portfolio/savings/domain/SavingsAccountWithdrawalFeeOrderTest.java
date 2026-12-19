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
package org.apache.fineract.portfolio.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A withdrawal that triggers an automatic withdrawal fee produces two transactions on the same date. They must be
 * ordered withdrawal first, fee second: that is the order the two rows are given their ids in (the withdrawal is
 * flushed on its own by SavingsAccountDomainServiceJpa to generate its id, the fee follows with the account's cascade)
 * and the order {@code @OrderBy("dateOf, createdDate, id")} reloads them in.
 *
 * <p>
 * If the in-memory order disagrees with that, {@link SavingsAccount#recalculateDailyBalances} walks the pair the other
 * way round and assigns each transaction the other one's running balance, so the latest transaction on the account no
 * longer carries the account balance. See FINERACT-1957.
 */
class SavingsAccountWithdrawalFeeOrderTest {

    private static final MonetaryCurrency CURRENCY = new MonetaryCurrency("USD", 2, 0);
    private static final LocalDate ACTIVATED_ON = LocalDate.of(2026, 1, 1);
    private static final LocalDate TRANSACTION_DATE = LocalDate.of(2026, 1, 10);
    private static final BigDecimal OPENING_BALANCE = new BigDecimal("1000");
    private static final BigDecimal WITHDRAWAL_AMOUNT = new BigDecimal("100");
    /** 1% of the withdrawn amount, the charge from the FINERACT-1957 report. */
    private static final BigDecimal FEE_PERCENTAGE = BigDecimal.ONE;
    private static final BigDecimal EXPECTED_FEE = new BigDecimal("1.00");

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("default", 6); // HALF_EVEN
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TRANSACTION_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCache();
    }

    @Test
    void withdraw_addsTheWithdrawalBeforeItsWithdrawalFee() {
        final SavingsAccount account = activeAccountWithPercentageWithdrawalFee();

        account.withdraw(withdrawalDto(), true, false, null, "ref-1", false);

        final List<SavingsAccountTransaction> transactions = account.getTransactions();
        assertThat(transactions).hasSize(2);
        assertThat(transactions.get(0).isWithdrawal()).as("the withdrawal is added first").isTrue();
        assertThat(transactions.get(1).isWithdrawalFee()).as("its fee is added second").isTrue();
        assertThat(transactions.get(1).getAmount()).isEqualByComparingTo(EXPECTED_FEE);
    }

    @Test
    void recalculateDailyBalances_givesTheLatestTransactionTheAccountBalance() {
        final SavingsAccount account = activeAccountWithPercentageWithdrawalFee();
        account.withdraw(withdrawalDto(), true, false, null, "ref-1", false);

        account.recalculateDailyBalances(Money.of(CURRENCY, OPENING_BALANCE), TRANSACTION_DATE, false, false);

        final List<SavingsAccountTransaction> transactions = account.getTransactions();
        final SavingsAccountTransaction withdrawal = transactions.get(0);
        final SavingsAccountTransaction fee = transactions.get(1);

        // 1000 - 100 = 900 on the withdrawal, then 900 - 1 = 899 on the fee that follows it
        assertThat(withdrawal.getRunningBalance()).as("running balance on the withdrawal").isEqualByComparingTo("900.00");
        assertThat(fee.getRunningBalance()).as("running balance on the withdrawal fee").isEqualByComparingTo("899.00");
    }

    private static SavingsAccountTransactionDTO withdrawalDto() {
        return new SavingsAccountTransactionDTO(DateUtils.DEFAULT_DATE_FORMATTER, TRANSACTION_DATE, null, WITHDRAWAL_AMOUNT, null, null,
                null);
    }

    private static SavingsAccount activeAccountWithPercentageWithdrawalFee() {
        final Charge chargeDefinition = mock(Charge.class);
        when(chargeDefinition.getChargeTimeType()).thenReturn(ChargeTimeType.WITHDRAWAL_FEE.getValue());
        when(chargeDefinition.getChargeCalculation()).thenReturn(ChargeCalculationType.PERCENT_OF_AMOUNT.getValue());
        when(chargeDefinition.isPenalty()).thenReturn(false);

        final SavingsAccountCharge charge = SavingsAccountCharge.createNewWithoutSavingsAccount(chargeDefinition, FEE_PERCENTAGE,
                ChargeTimeType.WITHDRAWAL_FEE, ChargeCalculationType.PERCENT_OF_AMOUNT, null, true, null, null);

        final SavingsAccount account = new SavingsAccount();
        setField(account, "status", SavingsAccountStatusType.ACTIVE.getValue());
        setField(account, "activatedOnDate", ACTIVATED_ON);
        setField(account, "currency", CURRENCY);
        setField(account, "transactions", new ArrayList<SavingsAccountTransaction>());
        final HashSet<SavingsAccountCharge> charges = new HashSet<>();
        charges.add(charge);
        setField(account, "charges", charges);

        final SavingsAccountSummary summary = new SavingsAccountSummary();
        setField(summary, "accountBalance", OPENING_BALANCE, SavingsAccountSummary.class);
        setField(account, "summary", summary);

        charge.update(account);
        return account;
    }

    private static void setField(final Object target, final String fieldName, final Object value) {
        setField(target, fieldName, value, SavingsAccount.class);
    }

    private static void setField(final Object target, final String fieldName, final Object value, final Class<?> declaringClass) {
        try {
            final Field field = declaringClass.getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to set field " + fieldName, e);
        }
    }
}
