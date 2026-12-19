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
package org.apache.fineract.portfolio.savings.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.List;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The GSIM deposit body used to be read straight out of the JSON with no validation, so a missing savingsArray, an
 * entry that was not an object, and a missing or non-numeric childAccountId each left the platform with an HTTP 500
 * instead of a validation error, and an empty array returned a null command result. An explicit null or a non-array
 * value failed even earlier, inside arrayOfParameterNamed.
 */
@ExtendWith(MockitoExtension.class)
class SavingsAccountGsimDepositValidationTest {

    @InjectMocks
    private SavingsAccountWritePlatformServiceJpaRepositoryImpl service;

    @Test
    void aMissingSavingsArrayIsRejectedThroughTheCommand() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.gsimDeposit(1L, commandWithBody("{\"note\": \"no array here\"}"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.savingsArray.cannot.be.blank", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void anExplicitlyNullSavingsArrayIsRejected() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.gsimDeposit(1L, commandWithBody("{\"savingsArray\": null}"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.savingsArray.cannot.be.blank", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void aSavingsArrayThatIsNotAnArrayIsRejected() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.gsimDeposit(1L, commandWithBody("{\"savingsArray\": \"x\"}"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.savingsArray.must.be.an.array", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void aSavingsArrayGivenAsAnObjectIsRejected() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.gsimDeposit(1L, commandWithBody("{\"savingsArray\": {\"childAccountId\": 1}}"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.savingsArray.must.be.an.array", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void anEmptySavingsArrayIsRejected() {
        final List<ApiParameterError> errors = errorsOf(
                assertThrows(PlatformApiDataValidationException.class, () -> service.validateGsimDeposit(array("[]"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.savingsArray.cannot.be.blank", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void anEntryThatIsNotAnObjectIsRejected() {
        final List<ApiParameterError> errors = errorsOf(
                assertThrows(PlatformApiDataValidationException.class, () -> service.validateGsimDeposit(array("[1, 2]"))));

        assertEquals(2, errors.size());
        assertEquals("validation.msg.savingsaccount.savingsArray.must.contain.objects", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void anEntryWithoutAChildAccountIdIsRejected() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.validateGsimDeposit(array("[{\"transactionAmount\": 100}]"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.childAccountId.cannot.be.blank", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void aNonNumericChildAccountIdIsRejected() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.validateGsimDeposit(array("[{\"childAccountId\": \"abc\"}]"))));

        assertEquals(1, errors.size());
        assertEquals("validation.msg.savingsaccount.childAccountId.must.be.a.number", errors.get(0).getUserMessageGlobalisationCode());
    }

    @Test
    void everyBadEntryIsReportedTogether() {
        final List<ApiParameterError> errors = errorsOf(assertThrows(PlatformApiDataValidationException.class,
                () -> service.validateGsimDeposit(array("[{\"childAccountId\": 1}, {}, {\"childAccountId\": \"x\"}]"))));

        assertEquals(2, errors.size());
    }

    @Test
    void aWellFormedArrayIsAccepted() {
        assertDoesNotThrow(() -> service.validateGsimDeposit(array("[{\"childAccountId\": 1}, {\"childAccountId\": 2}]")));
    }

    @Test
    void aChildAccountIdGivenAsANumericStringIsStillAccepted() {
        // getAsLong() reads this fine today, so the new check must not start rejecting it
        assertDoesNotThrow(() -> service.validateGsimDeposit(array("[{\"childAccountId\": \"7\"}]")));
    }

    private static JsonCommand commandWithBody(final String json) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.parsedJson()).thenReturn(JsonParser.parseString(json));
        return command;
    }

    private static JsonArray array(final String json) {
        return JsonParser.parseString(json).getAsJsonArray();
    }

    private static List<ApiParameterError> errorsOf(final PlatformApiDataValidationException exception) {
        return exception.getErrors();
    }
}
