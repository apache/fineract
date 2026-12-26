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
package org.apache.fineract.portfolio.paymentdetail.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetailRepository;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeRepository;
import org.apache.fineract.portfolio.paymenttype.exception.PaymentTypeNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentDetailWritePlatformServiceJpaRepositoryImplTest {

    private static final Long PAYMENT_TYPE_ID = 3L;

    @Mock
    private PaymentDetailRepository paymentDetailRepository;
    @Mock
    private PaymentTypeRepository paymentTypeRepository;
    @Mock
    private PaymentType paymentType;

    private PaymentDetailWritePlatformServiceJpaRepositoryImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentDetailWritePlatformServiceJpaRepositoryImpl(paymentDetailRepository, paymentTypeRepository);
    }

    @Test
    void createPaymentDetailTakesAllFieldsFromTheCommand() {
        when(paymentTypeRepository.findById(PAYMENT_TYPE_ID)).thenReturn(Optional.of(paymentType));
        when(paymentType.getId()).thenReturn(PAYMENT_TYPE_ID);
        final Map<String, Object> changes = new LinkedHashMap<>();

        final PaymentDetail paymentDetail = service.createPaymentDetail(command("""
                {"paymentTypeId": 3, "accountNumber": "acc-1", "checkNumber": "chk-2", "routingCode": "rt-3",
                 "receiptNumber": "rcp-4", "bankNumber": "bank-5"}
                """), changes);

        assertSame(paymentType, paymentDetail.getPaymentType());
        assertEquals("acc-1", paymentDetail.getAccountNumber());
        assertEquals("chk-2", paymentDetail.getCheckNumber());
        assertEquals("rt-3", paymentDetail.getRoutingCode());
        assertEquals("rcp-4", paymentDetail.getReceiptNumber());
        assertEquals("bank-5", paymentDetail.getBankNumber());
        assertEquals(Map.of("accountNumber", "acc-1", "checkNumber", "chk-2", "routingCode", "rt-3", "receiptNumber", "rcp-4", "bankNumber",
                "bank-5", "paymentTypeId", PAYMENT_TYPE_ID), changes);
    }

    @Test
    void createPaymentDetailLeavesBlankFieldsOutOfTheChanges() {
        when(paymentTypeRepository.findById(PAYMENT_TYPE_ID)).thenReturn(Optional.of(paymentType));
        when(paymentType.getId()).thenReturn(PAYMENT_TYPE_ID);
        final Map<String, Object> changes = new LinkedHashMap<>();

        final PaymentDetail paymentDetail = service.createPaymentDetail(command("""
                {"paymentTypeId": 3, "accountNumber": " ", "receiptNumber": "rcp-4"}
                """), changes);

        // JsonCommand returns blank and missing string parameters as an empty string
        assertEquals("", paymentDetail.getAccountNumber());
        assertEquals("", paymentDetail.getCheckNumber());
        assertEquals(Map.of("receiptNumber", "rcp-4", "paymentTypeId", PAYMENT_TYPE_ID), changes);
    }

    @Test
    void createPaymentDetailWithoutPaymentTypeReturnsNull() {
        final Map<String, Object> changes = new LinkedHashMap<>();

        assertNull(service.createPaymentDetail(command("""
                {"accountNumber": "acc-1"}
                """), changes));
        assertTrue(changes.isEmpty());
        verifyNoInteractions(paymentTypeRepository);
    }

    @Test
    void createPaymentDetailWithUnknownPaymentTypeFails() {
        when(paymentTypeRepository.findById(PAYMENT_TYPE_ID)).thenReturn(Optional.empty());

        assertThrows(PaymentTypeNotFoundException.class, () -> service.createPaymentDetail(command("""
                {"paymentTypeId": 3}
                """), new LinkedHashMap<>()));
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), new FromJsonHelper(), "paymentdetails", null, null, null, null, null,
                null, null, null, null, null, null, null, null);
    }
}
