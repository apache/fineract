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
package org.apache.fineract.portfolio.charge.validation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.charge.exception.ChargeDueAtDisbursementCannotBePenaltyException;
import org.apache.fineract.portfolio.charge.exception.ChargeMustBePenaltyException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Tests {@link ChargeDefinitionValidator}: which requests it rejects, and the error codes, messages and parameters it
 * reports.
 */
class ChargeDefinitionValidatorTest {

    private static final String NAME = "Fee";

    @ParameterizedTest
    @EnumSource(value = ChargeTimeType.class, names = { "SPECIFIED_DUE_DATE", "SAVINGS_ACTIVATION", "SAVINGS_CLOSURE", "WITHDRAWAL_FEE",
            "ANNUAL_FEE", "MONTHLY_FEE", "OVERDRAFT_FEE", "WEEKLY_FEE", "SAVINGS_NOACTIVITY_FEE" })
    void savingsChargeIsNotCheckedByLoanPenaltyRules(final ChargeTimeType chargeTime) {
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.SAVINGS, chargeTime, false));
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.SAVINGS, chargeTime, true));
    }

    @ParameterizedTest
    @EnumSource(value = ChargeTimeType.class, names = { "DISBURSEMENT", "TRANCHE_DISBURSEMENT" })
    void loanPenaltyDueAtDisbursementIsRejected(final ChargeTimeType chargeTime) {
        final ChargeDueAtDisbursementCannotBePenaltyException rejection = assertThrows(
                ChargeDueAtDisbursementCannotBePenaltyException.class,
                () -> validate(ChargeAppliesTo.LOAN, chargeTime, true));

        assertEquals("error.msg.charge.due.at.disbursement.cannot.be.penalty", rejection.getGlobalisationMessageCode());
        assertEquals("Charge 'Fee' is invalid.", rejection.getDefaultUserMessage());
        assertArrayEquals(new Object[] { NAME, NAME }, rejection.getDefaultUserMessageArgs());
    }

    @ParameterizedTest
    @EnumSource(value = ChargeTimeType.class, names = { "DISBURSEMENT", "TRANCHE_DISBURSEMENT" })
    void loanFeeDueAtDisbursementIsAccepted(final ChargeTimeType chargeTime) {
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.LOAN, chargeTime, false));
    }

    @Test
    void loanOverdueFeeThatIsNotAPenaltyIsRejected() {
        final ChargeMustBePenaltyException rejection = assertThrows(ChargeMustBePenaltyException.class,
                () -> validate(ChargeAppliesTo.LOAN, ChargeTimeType.OVERDUE_INSTALLMENT, false));

        assertEquals("error.msg.charge.must.be.penalty", rejection.getGlobalisationMessageCode());
        assertEquals("Charge 'Fee' is invalid.", rejection.getDefaultUserMessage());
        assertArrayEquals(new Object[] { NAME, NAME }, rejection.getDefaultUserMessageArgs());
    }

    @Test
    void loanOverduePenaltyIsAccepted() {
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.LOAN, ChargeTimeType.OVERDUE_INSTALLMENT, true));
    }

    @ParameterizedTest
    @EnumSource(value = ChargeTimeType.class, names = { "SPECIFIED_DUE_DATE", "INSTALMENT_FEE", "DOWN_PAYMENT" })
    void loanChargeAtOtherTimesIsAcceptedAsFeeOrPenalty(final ChargeTimeType chargeTime) {
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.LOAN, chargeTime, false));
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.LOAN, chargeTime, true));
    }

    @Test
    void workingCapitalLoanChargeIsNotCheckedByTheLoanRules() {
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.WORKING_CAPITAL_LOAN, ChargeTimeType.DISBURSEMENT, true));
    }

    @Test
    void clientChargeIsNotCheckedByTheLoanRules() {
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.CLIENT, ChargeTimeType.SPECIFIED_DUE_DATE, true));
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.CLIENT, ChargeTimeType.DISBURSEMENT, true));
        assertDoesNotThrow(() -> validate(ChargeAppliesTo.CLIENT, ChargeTimeType.OVERDUE_INSTALLMENT, false));
    }

    private static void validate(final ChargeAppliesTo chargeAppliesTo, final ChargeTimeType chargeTime, final boolean penalty) {
        ChargeDefinitionValidator.validatePenaltyRules(NAME, chargeAppliesTo, chargeTime, penalty);
    }
}