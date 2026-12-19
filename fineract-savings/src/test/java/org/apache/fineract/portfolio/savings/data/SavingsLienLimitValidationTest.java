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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;

/**
 * Both lien validators declare {@code overdraftLimit} and {@code maxAllowedLienLimit} optional with
 * {@code ignoreIfNull} and then compared them with {@code overdraftLimit.compareTo(maxAllowedLienLimit)}, so a request
 * that turned both flags on and left either amount out answered HTTP 500 with a NullPointerException. A missing amount
 * means zero, which is how the entity stores it, so the comparison is made the same way.
 */
class SavingsLienLimitValidationTest {

    private static final String LIEN_RULE = "Overdraft.limit.can.not.be.greater.than.lien.limit";

    private final SavingsProductDataValidator productValidator = new SavingsProductDataValidator(new FromJsonHelper(),
            mock(SavingsProductAccountingDataValidator.class));
    private final SavingsAccountDataValidator accountValidator = new SavingsAccountDataValidator(new FromJsonHelper());

    @Test
    void aProductWithLienAndOverdraftButNoOverdraftLimitIsReportedAndNotCrashed() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> productValidator.validateForCreate("{\"lienAllowed\":true,\"allowOverdraft\":true}"));

        assertFalse(breaksTheLienRule(exception), "a missing overdraft limit is zero and cannot exceed the lien limit");
    }

    @Test
    void aProductWithLienAndOverdraftButNoLienLimitIsReportedAndNotCrashed() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, () -> productValidator
                .validateForCreate("{\"lienAllowed\":true,\"allowOverdraft\":true,\"overdraftLimit\":100,\"locale\":\"en\"}"));

        assertTrue(breaksTheLienRule(exception), "an overdraft limit above a lien limit of zero still breaks the rule");
    }

    @Test
    void aProductWhoseOverdraftLimitExceedsItsLienLimitStillBreaksTheRule() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> productValidator.validateForCreate(
                        "{\"lienAllowed\":true,\"allowOverdraft\":true,\"overdraftLimit\":200,\"maxAllowedLienLimit\":100,\"locale\":\"en\"}"));

        assertTrue(breaksTheLienRule(exception));
    }

    @Test
    void aProductWhoseOverdraftLimitIsWithinItsLienLimitDoesNotBreakTheRule() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> productValidator.validateForCreate(
                        "{\"lienAllowed\":true,\"allowOverdraft\":true,\"overdraftLimit\":100,\"maxAllowedLienLimit\":200,\"locale\":\"en\"}"));

        assertFalse(breaksTheLienRule(exception));
    }

    @Test
    void anAccountWithLienAndOverdraftButNoOverdraftLimitIsReportedAndNotCrashed() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> accountValidator.validateForSubmit("{\"lienAllowed\":true,\"allowOverdraft\":true}"));

        assertFalse(breaksTheLienRule(exception), "a missing overdraft limit is zero and cannot exceed the lien limit");
    }

    @Test
    void anAccountWithLienAndOverdraftButNoLienLimitIsReportedAndNotCrashed() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, () -> accountValidator
                .validateForSubmit("{\"lienAllowed\":true,\"allowOverdraft\":true,\"overdraftLimit\":100,\"locale\":\"en\"}"));

        assertTrue(breaksTheLienRule(exception), "an overdraft limit above a lien limit of zero still breaks the rule");
    }

    @Test
    void anAccountWhoseOverdraftLimitExceedsItsLienLimitStillBreaksTheRule() {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> accountValidator.validateForSubmit(
                        "{\"lienAllowed\":true,\"allowOverdraft\":true,\"overdraftLimit\":200,\"maxAllowedLienLimit\":100,\"locale\":\"en\"}"));

        assertTrue(breaksTheLienRule(exception));
    }

    private static boolean breaksTheLienRule(final PlatformApiDataValidationException exception) {
        return exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode)
                .anyMatch(code -> code != null && code.endsWith(LIEN_RULE));
    }
}
