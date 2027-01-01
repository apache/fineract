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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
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
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.RescheduleLoansApiConstants;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanRescheduleRequest;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class LoanRescheduleRequestDataValidatorImplTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, null);
    private static final LocalDate DISBURSEMENT_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate INSTALLMENT_FROM_DATE = LocalDate.of(2026, 1, 1);
    private static final LocalDate INSTALLMENT_DUE_DATE = LocalDate.of(2026, 2, 1);
    private static final LocalDate ADJUSTED_DUE_DATE = LocalDate.of(2026, 3, 1);
    private static final LocalDate OVERDUE_CHARGE_DUE_DATE = LocalDate.of(2026, 2, 2);
    private static final LocalDate SUBMITTED_ON_DATE = LocalDate.of(2026, 2, 5);
    private static final LocalDate APPROVED_ON_DATE = LocalDate.of(2026, 2, 6);

    private MockedStatic<MoneyHelper> moneyHelper;

    @BeforeEach
    void setUp() {
        moneyHelper = mockStatic(MoneyHelper.class);
        moneyHelper.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelper.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterEach
    void tearDown() {
        moneyHelper.close();
    }

    @Test
    void validateEMIAndEndDateShouldFailWhenEndDateBeforeRescheduleFromDate() {
        FromJsonHelper fromJsonHelper = mock(FromJsonHelper.class);
        JsonElement jsonElement = mock(JsonElement.class);
        LocalDate rescheduleFromDate = LocalDate.of(2026, 3, 10);
        LocalDate endDate = LocalDate.of(2026, 3, 9);

        when(fromJsonHelper.extractLocalDateNamed(RescheduleLoansApiConstants.endDateParamName, jsonElement)).thenReturn(endDate);
        when(fromJsonHelper.extractBigDecimalWithLocaleNamed(RescheduleLoansApiConstants.emiParamName, jsonElement))
                .thenReturn(BigDecimal.valueOf(100));

        List<ApiParameterError> errors = new ArrayList<>();
        DataValidatorBuilder dataValidatorBuilder = new DataValidatorBuilder(errors).resource("loanreschedule");

        LoanRescheduleRequestDataValidatorImpl.validateEMIAndEndDate(fromJsonHelper, jsonElement, rescheduleFromDate, dataValidatorBuilder);

        assertEquals(1, errors.size());
        assertEquals(RescheduleLoansApiConstants.endDateParamName, errors.getFirst().getParameterName());
        assertTrue(errors.getFirst().getUserMessageGlobalisationCode().contains("end.date.before.reschedule.from.date"));
    }

    @Test
    void validateEMIAndEndDateShouldAllowNonInstallmentEndDate() {
        FromJsonHelper fromJsonHelper = mock(FromJsonHelper.class);
        JsonElement jsonElement = mock(JsonElement.class);
        LocalDate rescheduleFromDate = LocalDate.of(2026, 3, 10);
        LocalDate endDate = LocalDate.of(2026, 4, 13);

        when(fromJsonHelper.extractLocalDateNamed(RescheduleLoansApiConstants.endDateParamName, jsonElement)).thenReturn(endDate);
        when(fromJsonHelper.extractBigDecimalWithLocaleNamed(RescheduleLoansApiConstants.emiParamName, jsonElement))
                .thenReturn(BigDecimal.valueOf(100));

        List<ApiParameterError> errors = new ArrayList<>();
        DataValidatorBuilder dataValidatorBuilder = new DataValidatorBuilder(errors).resource("loanreschedule");

        LoanRescheduleRequestDataValidatorImpl.validateEMIAndEndDate(fromJsonHelper, jsonElement, rescheduleFromDate, dataValidatorBuilder);

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateForOverdueChargesShouldRefuseUnpaidOverdueCharge() {
        LoanCharge unpaid = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        List<ApiParameterError> errors = runOverdueChargeValidation(Set.of(unpaid));

        assertHasOverdueChargeError(errors);
    }

    @Test
    void validateForOverdueChargesShouldRefusePaidOverdueCharge() {
        LoanCharge paid = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        paid.markAsFullyPaid();
        List<ApiParameterError> errors = runOverdueChargeValidation(Set.of(paid));

        assertHasOverdueChargeError(errors);
    }

    @Test
    void validateForOverdueChargesShouldRefusePartlyPaidOverdueCharge() {
        LoanCharge partlyPaid = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        partlyPaid.updatePaidAmountBy(Money.of(USD, BigDecimal.valueOf(20)), null, Money.zero(USD));
        List<ApiParameterError> errors = runOverdueChargeValidation(Set.of(partlyPaid));

        assertHasOverdueChargeError(errors);
    }

    @Test
    void validateForOverdueChargesShouldRefusePartlyPaidAndRemainderWaivedOverdueCharge() {
        LoanCharge partlyPaidThenWaived = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        partlyPaidThenWaived.updatePaidAmountBy(Money.of(USD, BigDecimal.valueOf(20)), null, Money.zero(USD));
        partlyPaidThenWaived.waive(USD, null);

        assertTrue(partlyPaidThenWaived.isWaived());
        assertEquals(0, BigDecimal.valueOf(20).compareTo(partlyPaidThenWaived.getAmountPaid()));

        List<ApiParameterError> errors = runOverdueChargeValidation(Set.of(partlyPaidThenWaived));

        assertHasOverdueChargeError(errors);
    }

    @Test
    void validateForOverdueChargesShouldAllowFullyWaivedOverdueChargeWithNothingPaid() {
        LoanCharge fullyWaivedNullPaid = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        fullyWaivedNullPaid.waive(USD, null);

        LoanCharge fullyWaivedZeroPaid = createOverdueCharge(BigDecimal.valueOf(30), OVERDUE_CHARGE_DUE_DATE.plusDays(1));
        fullyWaivedZeroPaid.setAmountPaid(BigDecimal.ZERO);
        fullyWaivedZeroPaid.waive(USD, null);

        Set<LoanCharge> charges = new LinkedHashSet<>();
        charges.add(fullyWaivedNullPaid);
        charges.add(fullyWaivedZeroPaid);

        List<ApiParameterError> errors = runOverdueChargeValidation(charges);

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateForOverdueChargesShouldAllowInactiveOverdueCharge() {
        LoanCharge inactive = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        inactive.setActive(false);

        List<ApiParameterError> errors = runOverdueChargeValidation(Set.of(inactive));

        assertTrue(errors.isEmpty());
    }

    @Test
    void validateForOverdueChargesShouldRefuseWhenAnyDisqualifyingChargeExistsAlongsideAllowedCharges() {
        LoanCharge fullyWaived = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        fullyWaived.waive(USD, null);

        LoanCharge inactive = createOverdueCharge(BigDecimal.valueOf(40), OVERDUE_CHARGE_DUE_DATE.plusDays(1));
        inactive.setActive(false);

        LoanCharge unpaid = createOverdueCharge(BigDecimal.valueOf(30), OVERDUE_CHARGE_DUE_DATE.plusDays(2));

        Set<LoanCharge> charges = new LinkedHashSet<>();
        charges.add(fullyWaived);
        charges.add(inactive);
        charges.add(unpaid);

        List<ApiParameterError> errors = runOverdueChargeValidation(charges);

        assertHasOverdueChargeError(errors);
    }

    @Test
    void validateForOverdueChargesShouldAllowOverdueChargeDatedOnOrBeforeInstallmentFromDate() {
        LoanCharge onFromDate = createOverdueCharge(BigDecimal.valueOf(50), INSTALLMENT_FROM_DATE);
        List<ApiParameterError> errors = runOverdueChargeValidation(Set.of(onFromDate));

        assertTrue(errors.isEmpty());
    }

    @Test
    void cumulativeLoanCreateAllowsUnpaidOverdueChargeThenApproveRefusesUntilWaived() {
        FromJsonHelper fromJsonHelper = new FromJsonHelper();
        LoanRescheduleRequestDataValidator progressiveDelegate = mock(LoanRescheduleRequestDataValidator.class);
        LoanRescheduleRequestDataValidatorImpl validator = new LoanRescheduleRequestDataValidatorImpl(fromJsonHelper, progressiveDelegate);

        LoanCharge overdueCharge = createOverdueCharge(BigDecimal.valueOf(50), OVERDUE_CHARGE_DUE_DATE);
        Loan loan = mockCumulativeActiveLoan(Set.of(overdueCharge));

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
        JsonCommand createCommand = JsonCommand.from(createJson, fromJsonHelper.parse(createJson), fromJsonHelper, null, null, null, null,
                null, 1L, null, null, null, null, null, null, null, null);

        // 1. Create succeeds even with an unpaid overdue penalty
        assertDoesNotThrow(() -> validator.validateForCreateAction(createCommand, loan));

        String approveJson = """
                {
                  "locale": "en",
                  "dateFormat": "yyyy-MM-dd",
                  "approvedOnDate": "2026-02-06"
                }
                """;
        JsonCommand approveCommand = JsonCommand.from(approveJson, fromJsonHelper.parse(approveJson), fromJsonHelper, null, null, null,
                null, null, 1L, null, null, null, null, null, null, null, null);

        LoanRescheduleRequest request = mock(LoanRescheduleRequest.class);
        when(request.getLoan()).thenReturn(loan);
        when(request.getSubmittedOnDate()).thenReturn(SUBMITTED_ON_DATE);
        when(request.getStatusEnum()).thenReturn(LoanStatus.SUBMITTED_AND_PENDING_APPROVAL.getValue());
        when(request.getRescheduleFromDate()).thenReturn(INSTALLMENT_DUE_DATE);

        // 2. Approve refuses while the overdue penalty is unpaid
        PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForApproveAction(approveCommand, request));
        assertHasOverdueChargeError(ex.getErrors());

        // 3. Waive the overdue penalty, then approve succeeds
        overdueCharge.waive(USD, null);
        assertDoesNotThrow(() -> validator.validateForApproveAction(approveCommand, request));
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

    private static List<ApiParameterError> runOverdueChargeValidation(Set<LoanCharge> charges) {
        Loan loan = mock(Loan.class);
        when(loan.getLoanCharges()).thenReturn(charges);

        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, INSTALLMENT_FROM_DATE,
                INSTALLMENT_DUE_DATE, BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);

        List<ApiParameterError> errors = new ArrayList<>();
        DataValidatorBuilder dataValidatorBuilder = new DataValidatorBuilder(errors).resource("loanreschedule");

        LoanRescheduleRequestDataValidatorImpl.validateForOverdueCharges(dataValidatorBuilder, loan, installment);
        return errors;
    }

    private static void assertHasOverdueChargeError(List<ApiParameterError> errors) {
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().getUserMessageGlobalisationCode().contains("not.allowed.due.to.overdue.charges"));
    }

    private static Loan mockCumulativeActiveLoan(Set<LoanCharge> charges) {
        Loan loan = mock(Loan.class);
        LoanProductRelatedDetail detail = mock(LoanProductRelatedDetail.class);
        LoanProduct product = mock(LoanProduct.class);

        when(detail.getLoanScheduleType()).thenReturn(LoanScheduleType.CUMULATIVE);
        when(detail.getAnnualNominalInterestRate()).thenReturn(BigDecimal.TEN);
        when(loan.getLoanProductRelatedDetail()).thenReturn(detail);
        when(loan.getLoanRepaymentScheduleDetail()).thenReturn(detail);
        when(loan.loanProduct()).thenReturn(product);
        when(loan.isChargedOff()).thenReturn(false);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.getStatus()).thenReturn(LoanStatus.ACTIVE);
        when(loan.getDisbursementDate()).thenReturn(DISBURSEMENT_DATE);
        when(loan.getLoanCharges()).thenReturn(charges);

        LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(loan, 1, INSTALLMENT_FROM_DATE,
                INSTALLMENT_DUE_DATE, BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.ZERO, false, null);
        when(loan.fetchLoanRepaymentScheduleInstallmentByDueDate(INSTALLMENT_DUE_DATE)).thenReturn(installment);
        return loan;
    }
}
