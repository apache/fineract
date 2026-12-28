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
package org.apache.fineract.portfolio.savings.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.service.BackdatedTransactionValidationService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SavingsAccountTransactionDataValidatorTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 3, 5);

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final SavingsAccountTransactionDataValidator validator = new SavingsAccountTransactionDataValidator(fromJsonHelper,
            mock(ConfigurationDomainService.class), mock(BackdatedTransactionValidationService.class));

    @Test
    void validateAccumulatesInvalidTransactionTimeWithOtherErrors() {
        JsonCommand command = new JsonCommand(1L, fromJsonHelper.parse("""
                {
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en",
                  "transactionDate": "01 March 2026",
                  "transactionTime": "invalid",
                  "paymentTypeId": 1
                }
                """), fromJsonHelper);

        assertThatThrownBy(() -> validator.validate(command)).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                exception -> {
                    assertThat(exception.getErrors())
                            .anyMatch(error -> SavingsApiConstants.transactionTimeParamName.equals(error.getParameterName()));
                    assertThat(exception.getErrors())
                            .anyMatch(error -> SavingsApiConstants.transactionAmountParamName.equals(error.getParameterName()));
                });
    }

    @Test
    void missingPaymentTypeWithPaymentDetailsIsReportedOnce() {
        assertThat(paymentTypeErrors("")).containsExactly("The parameter `paymentTypeId` is mandatory.");
    }

    @Test
    void paymentTypeNotGreaterThanZeroWithPaymentDetailsIsReportedOnce() {
        assertThat(paymentTypeErrors("\"paymentTypeId\": 0,")).containsExactly("The parameter `paymentTypeId` must be greater than 0.");
    }

    private List<String> paymentTypeErrors(String paymentType) {
        JsonCommand command = new JsonCommand(1L, fromJsonHelper.parse("""
                {
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en",
                  "transactionDate": "01 March 2026",
                  "transactionAmount": 10,
                  %s
                  "receiptNumber": "RCPT-1"
                }
                """.formatted(paymentType)), fromJsonHelper);

        PlatformApiDataValidationException exception = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> validator.validate(command));
        return exception.getErrors().stream().filter(error -> SavingsApiConstants.paymentTypeIdParamName.equals(error.getParameterName()))
                .map(ApiParameterError::getDefaultUserMessage).toList();
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void releaseAmountRejectsDepositTransaction() {
        SavingsAccount account = activeSavingsAccount();
        SavingsAccountTransaction deposit = SavingsAccountTransaction.deposit(account, mock(Office.class), null, LocalDate.of(2026, 3, 1),
                Money.of(usdCurrency(), BigDecimal.valueOf(1000)), "ref-1");

        assertRejectedAsNotOnHold(deposit);
    }

    @Test
    void releaseAmountRejectsWithdrawalTransaction() {
        SavingsAccount account = activeSavingsAccount();
        SavingsAccountTransaction withdrawal = SavingsAccountTransaction.withdrawal(account, mock(Office.class), null,
                LocalDate.of(2026, 3, 1), Money.of(usdCurrency(), BigDecimal.valueOf(250)), "ref-2");

        assertRejectedAsNotOnHold(withdrawal);
    }

    @Test
    void releaseAmountRejectsAmountReleaseTransaction() {
        SavingsAccount account = activeSavingsAccount();
        SavingsAccountTransaction hold = SavingsAccountTransaction.holdAmount(account, mock(Office.class), null, LocalDate.of(2026, 3, 1),
                Money.of(usdCurrency(), BigDecimal.valueOf(600)), false);
        SavingsAccountTransaction release = SavingsAccountTransaction.releaseAmount(hold, LocalDate.of(2026, 3, 2));

        assertRejectedAsNotOnHold(release);
    }

    @Test
    void releaseAmountRejectsReversedHoldTransaction() {
        SavingsAccount account = activeSavingsAccount();
        SavingsAccountTransaction reversedHold = SavingsAccountTransaction.holdAmount(account, mock(Office.class), null,
                LocalDate.of(2026, 3, 1), Money.of(usdCurrency(), BigDecimal.valueOf(600)), false);
        reversedHold.reverse();

        assertRejectedAsNotOnHold(reversedHold);
    }

    @Test
    void releaseAmountRejectsAlreadyReleasedHoldTransaction() {
        SavingsAccount account = activeSavingsAccount();
        SavingsAccountTransaction releasedHold = SavingsAccountTransaction.holdAmount(account, mock(Office.class), null,
                LocalDate.of(2026, 3, 1), Money.of(usdCurrency(), BigDecimal.valueOf(600)), false);
        releasedHold.updateReleaseId(99L);

        assertRejectedAsNotOnHold(releasedHold);
    }

    @Test
    void releaseAmountAcceptsActiveUnreleasedHoldTransaction() {
        SavingsAccount account = activeSavingsAccount();
        SavingsAccountTransaction hold = SavingsAccountTransaction.holdAmount(account, mock(Office.class), null, LocalDate.of(2026, 3, 1),
                Money.of(usdCurrency(), BigDecimal.valueOf(600)), false);

        SavingsAccountTransaction release = validator.validateReleaseAmountAndAssembleForm(hold);

        assertThat(release.isAmountRelease()).isTrue();
        assertThat(release.isReversed()).isFalse();
        assertThat(release.getAmount()).isEqualByComparingTo(BigDecimal.valueOf(600));
        assertThat(release.getTransactionDate()).isEqualTo(BUSINESS_DATE);
    }

    private void assertRejectedAsNotOnHold(SavingsAccountTransaction transaction) {
        PlatformApiDataValidationException exception = catchThrowableOfType(PlatformApiDataValidationException.class,
                () -> validator.validateReleaseAmountAndAssembleForm(transaction));
        assertThat(exception).isNotNull();
        assertThat(exception.getErrors()).anyMatch(error -> "validation.msg.savingsaccount.amount.validation.msg.amount.is.not.on.hold"
                .equals(error.getUserMessageGlobalisationCode()) && SavingsApiConstants.amountParamName.equals(error.getParameterName()));
    }

    private static SavingsAccount activeSavingsAccount() {
        SavingsAccount account = mock(SavingsAccount.class);
        when(account.isActive()).thenReturn(true);
        return account;
    }

    private static MonetaryCurrency usdCurrency() {
        return new MonetaryCurrency("USD", 2, 0);
    }
}
