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
package org.apache.fineract.portfolio.loanaccount.rescheduleloan.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRescheduleRequestToTermVariationMapping;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.RescheduleLoansApiConstants;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanRescheduleRequest;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProgressiveLoanRescheduleRequestDataValidatorTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, null);
    private static final LocalDate DISBURSEMENT_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate INSTALLMENT_FROM_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate INSTALLMENT_DUE_DATE = LocalDate.of(2026, 2, 1);
    private static final LocalDate OVERDUE_CHARGE_DUE_DATE = LocalDate.of(2026, 2, 2);
    private static final LocalDate SUBMITTED_ON_DATE = LocalDate.of(2026, 2, 5);

    @Mock
    private DataValidatorBuilder dataValidatorBuilder;

    @Mock
    private LoanRepaymentScheduleInstallment installment;

    @Mock
    private FromJsonHelper fromJsonHelper;

    private ProgressiveLoanRescheduleRequestDataValidator progressiveLoanRescheduleRequestDataValidator;
    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        progressiveLoanRescheduleRequestDataValidator = new ProgressiveLoanRescheduleRequestDataValidator(fromJsonHelper);
        when(dataValidatorBuilder.reset()).thenReturn(dataValidatorBuilder);
        when(dataValidatorBuilder.parameter(anyString())).thenReturn(dataValidatorBuilder);

        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
    }

    @Test
    void shouldFailWhenInstallmentIsNull() {
        progressiveLoanRescheduleRequestDataValidator.validateReschedulingInstallment(dataValidatorBuilder, null);

        verify(dataValidatorBuilder).reset();
        verify(dataValidatorBuilder).parameter(RescheduleLoansApiConstants.rescheduleFromDateParamName);
        verify(dataValidatorBuilder).failWithCode("repayment.schedule.installment.does.not.exist",
                "Repayment schedule installment does not exist");
    }

    @Test
    void shouldNotFailWhenInstallmentIsNotNull() {
        assertDoesNotThrow(
                () -> progressiveLoanRescheduleRequestDataValidator.validateReschedulingInstallment(dataValidatorBuilder, installment));

        verify(dataValidatorBuilder, never()).failWithCode(anyString(), anyString());
    }

    @Test
    void createShouldAllowUnpaidOverdueChargeForAdjustedDueDateAndApproveShouldRefuseUntilWaived() {
        FromJsonHelper realJsonHelper = new FromJsonHelper();
        ProgressiveLoanRescheduleRequestDataValidator validator = new ProgressiveLoanRescheduleRequestDataValidator(realJsonHelper);

        LoanCharge overdueCharge = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        Loan loan = mockProgressiveLoan(Set.of(overdueCharge));

        String createJson = """
                {
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "submittedOnDate": "2026-02-05",
                  "rescheduleFromDate": "2026-02-01",
                  "adjustedDueDate": "2026-03-01",
                  "rescheduleReasonId": 1
                }
                """;
        JsonCommand createCommand = toJsonCommand(realJsonHelper, createJson);

        // 1. Create succeeds with unpaid overdue charge
        assertDoesNotThrow(() -> validator.validateForCreateAction(createCommand, loan));

        JsonCommand approveCommand = toJsonCommand(realJsonHelper, """
                {
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "approvedOnDate": "2026-02-06"
                }
                """);
        LoanRescheduleRequest request = mockRescheduleRequest(loan, LoanTermVariationType.DUE_DATE);

        // 2. Approve refuses while overdue charge is unpaid
        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForApproveAction(approveCommand, request));
        assertEquals(1, ex.getErrors().size());
        assertTrue(ex.getErrors().getFirst().getUserMessageGlobalisationCode().contains("not.allowed.due.to.overdue.charges"));

        // 3. Approve succeeds once overdue charge is fully waived with nothing paid
        overdueCharge.waive(USD, null);
        assertDoesNotThrow(() -> validator.validateForApproveAction(approveCommand, request));
    }

    @Test
    void createShouldAllowUnpaidOverdueChargeForInterestRateChangeAndApproveShouldRefusePartlyPaidThenWaived() {
        FromJsonHelper realJsonHelper = new FromJsonHelper();
        ProgressiveLoanRescheduleRequestDataValidator validator = new ProgressiveLoanRescheduleRequestDataValidator(realJsonHelper);

        LoanCharge overdueCharge = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        Loan loan = mockProgressiveLoan(Set.of(overdueCharge));

        String createJson = """
                {
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "submittedOnDate": "2026-02-05",
                  "rescheduleFromDate": "2026-02-01",
                  "newInterestRate": 12.5,
                  "rescheduleReasonId": 1
                }
                """;
        JsonCommand createCommand = toJsonCommand(realJsonHelper, createJson);

        // 1. Create succeeds for progressive interest rate reschedule even with unpaid overdue charge
        assertDoesNotThrow(() -> validator.validateForCreateAction(createCommand, loan));

        // 2. Partially pay then waive remainder -> approve must still refuse
        overdueCharge.updatePaidAmountBy(Money.of(USD, BigDecimal.valueOf(10)), null, Money.zero(USD));
        overdueCharge.waive(USD, null);

        JsonCommand approveCommand = toJsonCommand(realJsonHelper, """
                {
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "approvedOnDate": "2026-02-06"
                }
                """);
        LoanRescheduleRequest request = mockRescheduleRequest(loan, LoanTermVariationType.INTEREST_RATE_FROM_INSTALLMENT);

        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForApproveAction(approveCommand, request));
        assertEquals(1, ex.getErrors().size());
        assertTrue(ex.getErrors().getFirst().getUserMessageGlobalisationCode().contains("not.allowed.due.to.overdue.charges"));

        // 3. Inactive overdue charge -> approve succeeds
        overdueCharge.setActive(false);
        assertDoesNotThrow(() -> validator.validateForApproveAction(approveCommand, request));
    }

    private static JsonCommand toJsonCommand(FromJsonHelper helper, String json) {
        return JsonCommand.from(json, helper.parse(json), helper, null, null, null, null, null, 1L, null, null, null, null, null, null,
                null, null);
    }

    private static LoanCharge createOverdueCharge(BigDecimal amount, LocalDate dueDate) {
        LoanCharge charge = new LoanCharge();
        charge.setChargeTime(ChargeTimeType.OVERDUE_INSTALLMENT.getValue());
        charge.setChargeCalculation(ChargeCalculationType.FLAT.getValue());
        charge.setPenaltyCharge(true);
        charge.setActive(true);
        charge.setDueDate(dueDate);
        charge.setAmount(amount);
        charge.setAmountOrPercentage(amount);
        charge.setAmountOutstanding(amount);
        return charge;
    }

    private static Loan mockProgressiveLoan(Set<LoanCharge> charges) {
        Loan loan = mock(Loan.class);
        LoanProduct product = mock(LoanProduct.class);
        when(loan.getLoanProduct()).thenReturn(product);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.getDisbursementDate()).thenReturn(DISBURSEMENT_DATE);
        when(loan.getLoanCharges()).thenReturn(charges);

        LoanRepaymentScheduleInstallment scheduleInstallment = new LoanRepaymentScheduleInstallment(loan, 1, INSTALLMENT_FROM_DATE,
                INSTALLMENT_DUE_DATE, BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);
        when(loan.fetchLoanRepaymentScheduleInstallmentByDueDate(INSTALLMENT_DUE_DATE)).thenReturn(scheduleInstallment);
        when(loan.getRelatedRepaymentScheduleInstallment(INSTALLMENT_DUE_DATE)).thenReturn(scheduleInstallment);
        return loan;
    }

    private static LoanRescheduleRequest mockRescheduleRequest(Loan loan, LoanTermVariationType termType) {
        LoanRescheduleRequest request = mock(LoanRescheduleRequest.class);
        LoanTermVariations variation = mock(LoanTermVariations.class);
        when(variation.getTermType()).thenReturn(termType);
        LoanRescheduleRequestToTermVariationMapping mapping = mock(LoanRescheduleRequestToTermVariationMapping.class);
        when(mapping.getLoanTermVariations()).thenReturn(variation);

        when(request.getLoan()).thenReturn(loan);
        when(request.getSubmittedOnDate()).thenReturn(SUBMITTED_ON_DATE);
        when(request.getStatusEnum()).thenReturn(LoanStatus.SUBMITTED_AND_PENDING_APPROVAL.getValue());
        when(request.getRescheduleFromDate()).thenReturn(INSTALLMENT_DUE_DATE);
        when(request.getLoanRescheduleRequestToTermVariationMappings()).thenReturn(Set.of(mapping));
        if (termType == LoanTermVariationType.INTEREST_RATE_FROM_INSTALLMENT) {
            when(request.getInterestRateFromInstallmentTermVariationIfExists()).thenReturn(variation);
        }
        return request;
    }
}
