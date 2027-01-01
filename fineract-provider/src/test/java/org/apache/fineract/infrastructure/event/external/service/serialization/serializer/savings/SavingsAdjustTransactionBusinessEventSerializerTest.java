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
package org.apache.fineract.infrastructure.event.external.service.serialization.serializer.savings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionAdjustmentDataV1;
import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionDataV1;
import org.apache.fineract.infrastructure.event.business.domain.savings.transaction.SavingsAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.external.service.serialization.mapper.savings.SavingsAccountTransactionDataMapper;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionData;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.service.SavingsAccountReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsAdjustTransactionBusinessEventSerializerTest {

    private static final Long SAVINGS_ID = 7L;

    @Mock
    private SavingsAccountReadPlatformService service;
    @Mock
    private SavingsAccountTransactionDataMapper mapper;
    @Mock
    private SavingsAccount account;
    @InjectMocks
    private SavingsAdjustTransactionBusinessEventSerializer serializer;

    @BeforeEach
    void setUp() {
        when(account.getId()).thenReturn(SAVINGS_ID);
        when(account.depositAccountType()).thenReturn(DepositAccountType.SAVINGS_DEPOSIT);
    }

    @Test
    void serializesTheAdjustedAndTheNewTransaction() {
        final SavingsAccountTransactionDataV1 adjustedAvro = new SavingsAccountTransactionDataV1();
        final SavingsAccountTransactionDataV1 replacementAvro = new SavingsAccountTransactionDataV1();
        final SavingsAdjustTransactionBusinessEvent event = new SavingsAdjustTransactionBusinessEvent(
                new SavingsAdjustTransactionBusinessEvent.Data(transaction(1L, adjustedAvro), transaction(2L, replacementAvro)));

        final SavingsAccountTransactionAdjustmentDataV1 result = (SavingsAccountTransactionAdjustmentDataV1) serializer.toAvroDTO(event);

        assertTrue(serializer.canSerialize(event));
        assertEquals(SAVINGS_ID, event.getAggregateRootId());
        assertSame(adjustedAvro, result.getTransactionToAdjust());
        assertSame(replacementAvro, result.getNewTransactionDetail());
    }

    @Test
    void leavesTheNewTransactionEmptyWhenThereIsNone() {
        final SavingsAccountTransactionDataV1 adjustedAvro = new SavingsAccountTransactionDataV1();
        final SavingsAdjustTransactionBusinessEvent event = new SavingsAdjustTransactionBusinessEvent(
                new SavingsAdjustTransactionBusinessEvent.Data(transaction(1L, adjustedAvro), null));

        final SavingsAccountTransactionAdjustmentDataV1 result = (SavingsAccountTransactionAdjustmentDataV1) serializer.toAvroDTO(event);

        assertSame(adjustedAvro, result.getTransactionToAdjust());
        assertNull(result.getNewTransactionDetail());
    }

    private SavingsAccountTransaction transaction(final Long id, final SavingsAccountTransactionDataV1 avro) {
        final SavingsAccountTransaction transaction = mock(SavingsAccountTransaction.class);
        final SavingsAccountTransactionData data = mock(SavingsAccountTransactionData.class);
        when(transaction.getId()).thenReturn(id);
        when(transaction.getSavingsAccount()).thenReturn(account);
        when(service.retrieveSavingsTransaction(SAVINGS_ID, id, DepositAccountType.SAVINGS_DEPOSIT)).thenReturn(data);
        when(mapper.map(data)).thenReturn(avro);
        return transaction;
    }
}
