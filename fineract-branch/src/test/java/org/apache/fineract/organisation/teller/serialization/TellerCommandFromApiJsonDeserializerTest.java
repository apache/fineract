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
package org.apache.fineract.organisation.teller.serialization;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TellerCommandFromApiJsonDeserializerTest {

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private final TellerCommandFromApiJsonDeserializer underTest = new TellerCommandFromApiJsonDeserializer(fromJsonHelper);

    @Test
    public void testCashTxnValidJsonPassesValidation() throws JsonProcessingException {
        String json = cashTxnJson(BigDecimal.valueOf(1000), "10 September 2022", "Test note", "USD");
        assertDoesNotThrow(() -> underTest.validateForCashTxnForCashier(json));
    }

    @Test
    public void testCashTxnBlankOrNullJsonThrowsInvalidJsonException() {
        String whitespaceOnly = "   ";
        assertThrows(InvalidJsonException.class, () -> underTest.validateForCashTxnForCashier(null));
        assertThrows(InvalidJsonException.class, () -> underTest.validateForCashTxnForCashier(""));
        assertThrows(InvalidJsonException.class, () -> underTest.validateForCashTxnForCashier(whitespaceOnly));
    }

    @Test
    public void testCashTxnMissingTxnAmountThrowsValidationException() {
        assertPlatformValidationException("The parameter `txnAmount` is mandatory.", "validation.msg.teller.txnAmount.cannot.be.blank",
                () -> underTest.validateForCashTxnForCashier(cashTxnJson(null, "10 September 2022", "Test note", "USD")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-0.01", "-1000000" })
    public void testCashTxnNonPositiveTxnAmountThrowsValidationException(final String txnAmount) {
        assertPlatformValidationException("The parameter `txnAmount` must be greater than 0.",
                "validation.msg.teller.txnAmount.not.greater.than.zero", () -> underTest
                        .validateForCashTxnForCashier(cashTxnJson(new BigDecimal(txnAmount), "10 September 2022", "Test note", "USD")));
    }

    @Test
    public void testCashTxnMissingTxnDateThrowsValidationException() {
        assertPlatformValidationException("The parameter `txnDate` is mandatory.", "validation.msg.teller.txnDate.cannot.be.blank",
                () -> underTest.validateForCashTxnForCashier(cashTxnJson(BigDecimal.valueOf(1000), null, "Test note", "USD")));
    }

    @Test
    public void testCashTxnTxnNoteExceedingMaxLengthThrowsValidationException() {
        assertPlatformValidationException("The parameter `txnNote` exceeds max length of 200.",
                "validation.msg.teller.txnNote.exceeds.max.length", () -> underTest
                        .validateForCashTxnForCashier(cashTxnJson(BigDecimal.valueOf(1000), "10 September 2022", "A".repeat(201), "USD")));
    }

    @Test
    public void testCashTxnCurrencyCodeExceedingMaxLengthThrowsValidationException() {
        assertPlatformValidationException("The parameter `currencyCode` exceeds max length of 3.",
                "validation.msg.teller.currencyCode.exceeds.max.length", () -> underTest
                        .validateForCashTxnForCashier(cashTxnJson(BigDecimal.valueOf(1000), "10 September 2022", "Test note", "ABCD")));
    }

    /**
     * isFullDay used to be unboxed right after it was validated, and a validator collects its errors instead of
     * throwing, so a request that left isFullDay out answered HTTP 500 with a NullPointerException instead of the
     * mandatory-parameter error the line above had just recorded.
     */
    @Test
    void allocateCashierWithoutIsFullDayIsReportedAsAMissingParameter() throws JsonProcessingException {
        assertPlatformValidationException("The parameter `isFullDay` is mandatory.", "validation.msg.teller.isFullDay.cannot.be.blank",
                () -> underTest.validateForAllocateCashier(allocateCashierJson(null)));
    }

    @Test
    void allocateCashierWithAnExplicitlyNullIsFullDayIsReportedAsAMissingParameter() throws JsonProcessingException {
        final String json = allocateCashierJson(null).replace("\"endDate\"", "\"isFullDay\": null,\n  \"endDate\"");

        assertPlatformValidationException("The parameter `isFullDay` is mandatory.", "validation.msg.teller.isFullDay.cannot.be.blank",
                () -> underTest.validateForAllocateCashier(json));
    }

    @Test
    void allocateCashierForAFullDayNeedsNoTimes() throws JsonProcessingException {
        assertDoesNotThrow(() -> underTest.validateForAllocateCashier(allocateCashierJson(true)));
    }

    /**
     * The errors of the two start-time parameters used to be reported against "startTime", which is not a parameter the
     * command accepts, while the two end-time parameters were reported under their own names.
     */
    @Test
    void allocateCashierForAHalfDayNamesTheTimeParametersItIsMissing() throws JsonProcessingException {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.validateForAllocateCashier(allocateCashierJson(false)));

        assertEquals(List.of("hourStartTime", "minStartTime", "hourEndTime", "minEndTime"),
                exception.getErrors().stream().map(ApiParameterError::getParameterName).toList());
    }

    @NonNull
    private String allocateCashierJson(@Nullable Boolean isFullDay) throws JsonProcessingException {
        final Map<String, Object> map = new HashMap<>();
        map.put("dateFormat", "dd MMMM yyyy");
        map.put("locale", "en");
        map.put("staffId", 1L);
        map.put("startDate", "10 September 2022");
        map.put("endDate", "11 September 2022");
        Optional.ofNullable(isFullDay).ifPresent(value -> map.put("isFullDay", value));
        return createJsonCommand(map);
    }

    @NonNull
    private String cashTxnJson(@Nullable BigDecimal txnAmount, @Nullable String txnDate, @Nullable String txnNote,
            @Nullable String currencyCode) throws JsonProcessingException {
        Map<String, Object> map = new HashMap<>();
        map.put("dateFormat", "dd MMMM yyyy");
        map.put("locale", "en");
        Optional.ofNullable(txnAmount).ifPresent(a -> map.put("txnAmount", a));
        Optional.ofNullable(txnDate).ifPresent(d -> map.put("txnDate", d));
        Optional.ofNullable(txnNote).ifPresent(n -> map.put("txnNote", n));
        Optional.ofNullable(currencyCode).ifPresent(c -> map.put("currencyCode", c));
        return createJsonCommand(map);
    }

    @NonNull
    private String createJsonCommand(Map<String, Object> jsonMap) throws JsonProcessingException {
        ObjectMapper objectMapper = new ObjectMapper();
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(jsonMap);
    }

    private void assertPlatformValidationException(String message, String code, Executable executable) {
        PlatformApiDataValidationException validationException = assertThrows(PlatformApiDataValidationException.class, executable);
        assertPlatformException(message, code, validationException);
    }

    private void assertPlatformException(String expectedMessage, String expectedCode,
            PlatformApiDataValidationException platformApiDataValidationException) {
        Assertions.assertEquals(expectedMessage, platformApiDataValidationException.getErrors().get(0).getDefaultUserMessage());
        Assertions.assertEquals(expectedCode, platformApiDataValidationException.getErrors().get(0).getUserMessageGlobalisationCode());
    }
}
