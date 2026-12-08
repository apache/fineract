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
package org.apache.fineract.infrastructure.event.external.service.serialization.serializer.workingcapitalloan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.fineract.avro.workingcapitalloan.v1.WorkingCapitalLoanTransactionDataV1;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanAdjustTransactionBusinessEvent.Data;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanRepaymentTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.transaction.WorkingCapitalLoanTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.external.service.serialization.mapper.workingcapitalloan.WorkingCapitalLoanTransactionDataMapper;
import org.apache.fineract.infrastructure.event.external.service.serialization.serializer.ExternalEventCustomDataSerializer;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanTransactionData;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.service.WorkingCapitalLoanTransactionReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanTransactionBusinessEventSerializerTest {

    private static final Long LOAN_ID = 11L;
    private static final Long TRANSACTION_ID = 21L;

    @Mock
    private WorkingCapitalLoanTransactionReadPlatformService readPlatformService;

    @Mock
    private WorkingCapitalLoanTransactionDataMapper mapper;

    @Mock
    private ExternalEventCustomDataSerializer<WorkingCapitalLoanTransactionBusinessEvent> customDataSerializer;

    @Mock
    private WorkingCapitalLoanTransaction transaction;

    @Mock
    private WorkingCapitalLoan loan;

    private WorkingCapitalLoanTransactionData transactionData;
    private WorkingCapitalLoanTransactionDataV1 mappedTransaction;

    @BeforeEach
    void setUp() {
        transactionData = WorkingCapitalLoanTransactionData.builder().id(TRANSACTION_ID).wcLoanId(LOAN_ID).build();
        mappedTransaction = WorkingCapitalLoanTransactionDataV1.newBuilder().setId(TRANSACTION_ID).setWcLoanId(LOAN_ID).build();
    }

    @Test
    void canSerializeTransactionEvent() {
        assertThat(serializer(List.of()).canSerialize(event())).isTrue();
    }

    @Test
    void cannotSerializeAdjustTransactionEvent() {
        final WorkingCapitalLoanAdjustTransactionBusinessEvent event = new WorkingCapitalLoanAdjustTransactionBusinessEvent(
                Data.reversal(transactionData), LOAN_ID);

        assertThat(serializer(List.of()).canSerialize(event)).isFalse();
    }

    @Test
    void setsEmptyCustomDataWhenNoSerializerIsRegistered() {
        stubTransaction();

        final WorkingCapitalLoanTransactionDataV1 result = (WorkingCapitalLoanTransactionDataV1) serializer(List.of()).toAvroDTO(event());

        assertThat(result).isSameAs(mappedTransaction);
        assertThat(result.getCustomData()).isEmpty();
    }

    @Test
    void setsCustomDataFromRegisteredSerializers() {
        stubTransaction();
        final WorkingCapitalLoanRepaymentTransactionBusinessEvent event = event();
        final ByteBuffer metadata = ByteBuffer.wrap("{\"creditAccountId\":\"CR-1\"}".getBytes(StandardCharsets.UTF_8));
        when(customDataSerializer.serialize(event)).thenReturn(metadata);
        when(customDataSerializer.key()).thenReturn("loanMetaData");

        final WorkingCapitalLoanTransactionDataV1 result = (WorkingCapitalLoanTransactionDataV1) serializer(List.of(customDataSerializer))
                .toAvroDTO(event);

        assertThat(result.getCustomData()).containsEntry("loanMetaData", metadata);
    }

    @Test
    void supportedSchemaIsTheTransactionRecord() {
        assertThat(serializer(List.of()).getSupportedSchema()).isEqualTo(WorkingCapitalLoanTransactionDataV1.class);
    }

    private void stubTransaction() {
        when(transaction.getWcLoan()).thenReturn(loan);
        when(transaction.getId()).thenReturn(TRANSACTION_ID);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(readPlatformService.retrieveTransaction(LOAN_ID, TRANSACTION_ID)).thenReturn(transactionData);
        when(mapper.map(transactionData)).thenReturn(mappedTransaction);
    }

    private WorkingCapitalLoanRepaymentTransactionBusinessEvent event() {
        return new WorkingCapitalLoanRepaymentTransactionBusinessEvent(transaction, LOAN_ID);
    }

    private WorkingCapitalLoanTransactionBusinessEventSerializer serializer(
            final List<ExternalEventCustomDataSerializer<WorkingCapitalLoanTransactionBusinessEvent>> customDataSerializers) {
        return new WorkingCapitalLoanTransactionBusinessEventSerializer(readPlatformService, mapper, customDataSerializers);
    }
}
