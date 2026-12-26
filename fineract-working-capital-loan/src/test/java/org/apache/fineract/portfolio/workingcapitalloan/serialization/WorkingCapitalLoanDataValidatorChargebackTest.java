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
package org.apache.fineract.portfolio.workingcapitalloan.serialization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanTransactionAlreadyUndoneException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Pins the rules of a chargeback request: it is taken against an active repayment, on an active, closed (obligations
 * met) or overpaid loan, for a positive amount in the currency's scale that, with the chargebacks already booked
 * against that repayment, does not exceed it. It takes no transaction date.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanDataValidatorChargebackTest {

    private static final BigDecimal REPAYMENT_AMOUNT = new BigDecimal("100.00");

    private WorkingCapitalLoanDataValidator validator;

    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;
    @Mock
    private WorkingCapitalLoan loan;
    @Mock
    private WorkingCapitalLoanTransaction repayment;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 3, 15))));

        validator = new WorkingCapitalLoanDataValidator(new FromJsonHelper(), null, transactionRepository, null, null, null, null, null);
        lenient().when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        lenient().when(loan.getLoanStatus()).thenReturn(LoanStatus.ACTIVE);
        lenient().when(repayment.getId()).thenReturn(7L);
        lenient().when(repayment.getTypeOf()).thenReturn(LoanTransactionType.REPAYMENT);
        lenient().when(repayment.isReversed()).thenReturn(false);
        lenient().when(repayment.getTransactionAmount()).thenReturn(REPAYMENT_AMOUNT);
        lenient().when(transactionRepository.existsByExternalId(any())).thenReturn(false);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void shouldAcceptChargebackOfPartOfTheRepayment() {
        assertDoesNotThrow(() -> validate(body("40.00"), BigDecimal.ZERO));
    }

    @Test
    void shouldAcceptChargebackOfTheRestOfARepaymentAlreadyPartlyChargedBack() {
        assertDoesNotThrow(() -> validate(body("60.00"), new BigDecimal("40.00")));
    }

    @Test
    void shouldRejectChargebackAboveWhatIsLeftOfTheRepayment() {
        assertRejected(body("60.01"), new BigDecimal("40.00"), "chargeback.amount.exceeds.transaction.amount");
    }

    @Test
    void shouldRejectChargebackAboveTheRepayment() {
        assertRejected(body("100.01"), BigDecimal.ZERO, "chargeback.amount.exceeds.transaction.amount");
    }

    @Test
    void shouldRejectZeroAmount() {
        assertRejected(body("0"), BigDecimal.ZERO, "not.greater.than.zero");
    }

    @Test
    void shouldRejectMissingAmount() {
        final JsonObject json = new JsonObject();
        json.addProperty("locale", "en");
        assertRejected(json, BigDecimal.ZERO, "cannot.be.blank");
    }

    @Test
    void shouldRejectAmountFinerThanTheCurrency() {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validate(body("10.001"), BigDecimal.ZERO));
        assertThat(ex.getErrors()).extracting(error -> error.getParameterName())
                .contains(WorkingCapitalLoanConstants.transactionAmountParamName);
    }

    @Test
    void shouldRejectTransactionDate() {
        // A chargeback is booked on the business date.
        final JsonObject json = body("10.00");
        json.addProperty("dateFormat", "yyyy-MM-dd");
        json.addProperty(WorkingCapitalLoanConstants.transactionDateParamName, "2026-03-01");
        assertThrows(UnsupportedParameterException.class, () -> validate(json, BigDecimal.ZERO));
    }

    @Test
    void shouldRejectDuplicateExternalId() {
        when(transactionRepository.existsByExternalId(any())).thenReturn(true);
        final JsonObject json = body("10.00");
        json.addProperty(WorkingCapitalLoanConstants.externalIdParameterName, "cb-1");
        assertRejected(json, BigDecimal.ZERO, "already.exists");
    }

    @Test
    void shouldRejectReversedRepayment() {
        when(repayment.isReversed()).thenReturn(true);
        assertThrows(WorkingCapitalLoanTransactionAlreadyUndoneException.class, () -> validate(body("10.00"), BigDecimal.ZERO));
    }

    @Test
    void shouldRejectTransactionThatIsNotARepayment() {
        when(repayment.getTypeOf()).thenReturn(LoanTransactionType.GOODWILL_CREDIT);
        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> validate(body("10.00"), BigDecimal.ZERO));
        assertThat(ex.getGlobalisationMessageCode()).isEqualTo("error.msg.wc.loan.chargeback.transaction.type.not.supported");
    }

    @ParameterizedTest
    @EnumSource(value = LoanStatus.class, names = { "ACTIVE", "CLOSED_OBLIGATIONS_MET", "OVERPAID" })
    void shouldAcceptLoanStatus(final LoanStatus status) {
        when(loan.getLoanStatus()).thenReturn(status);
        assertDoesNotThrow(() -> validate(body("10.00"), BigDecimal.ZERO));
    }

    @ParameterizedTest
    @EnumSource(value = LoanStatus.class, names = { "CLOSED_WRITTEN_OFF", "APPROVED", "SUBMITTED_AND_PENDING_APPROVAL" })
    void shouldRejectLoanStatus(final LoanStatus status) {
        when(loan.getLoanStatus()).thenReturn(status);
        assertRejected(body("10.00"), BigDecimal.ZERO, "chargeback.not.allowed.for.loan.status");
    }

    @Test
    void shouldAcceptChargebackWhenTheLoanHasAPrincipalOnlyRule() {
        when(loan.getCreditAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanCreditAllocationRule(loan,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.PRINCIPAL_ONLY, List.of())));
        assertDoesNotThrow(() -> validate(body("10.00"), BigDecimal.ZERO));
    }

    @Test
    void shouldRejectChargebackWhenTheLoanHasARuleBasedRule() {
        // The rule based split is not implemented yet.
        when(loan.getCreditAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanCreditAllocationRule(loan,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.RULE_BASED,
                List.of(AllocationType.PENALTY, AllocationType.FEE, AllocationType.PRINCIPAL))));
        final GeneralPlatformDomainRuleException ex = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> validate(body("10.00"), BigDecimal.ZERO));
        assertThat(ex.getGlobalisationMessageCode()).isEqualTo("error.msg.wc.loan.chargeback.credit.allocation.strategy.not.supported");
    }

    private static JsonObject body(final String amount) {
        final JsonObject json = new JsonObject();
        json.addProperty("locale", "en");
        json.addProperty(WorkingCapitalLoanConstants.transactionAmountParamName, amount);
        return json;
    }

    private void validate(final JsonObject json, final BigDecimal alreadyChargedBack) {
        validator.validateChargeback(json.toString(), loan, repayment, alreadyChargedBack);
    }

    private void assertRejected(final JsonObject json, final BigDecimal alreadyChargedBack, final String errorCodeSuffix) {
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validate(json, alreadyChargedBack));
        assertThat(ex.getErrors()).extracting(error -> error.getUserMessageGlobalisationCode())
                .anyMatch(code -> code.endsWith(errorCodeSuffix));
    }
}
