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

import lombok.RequiredArgsConstructor;
import org.apache.avro.generic.GenericContainer;
import org.apache.fineract.avro.generator.ByteBufferSerializable;
import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionAdjustmentDataV1;
import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionDataV1;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.savings.transaction.SavingsAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.external.service.serialization.mapper.savings.SavingsAccountTransactionDataMapper;
import org.apache.fineract.infrastructure.event.external.service.serialization.serializer.BusinessEventSerializer;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.service.SavingsAccountReadPlatformService;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SavingsAdjustTransactionBusinessEventSerializer implements BusinessEventSerializer {

    private final SavingsAccountReadPlatformService service;
    private final SavingsAccountTransactionDataMapper mapper;

    @Override
    public <T> boolean canSerialize(BusinessEvent<T> event) {
        return event instanceof SavingsAdjustTransactionBusinessEvent;
    }

    @Override
    public <T> ByteBufferSerializable toAvroDTO(BusinessEvent<T> rawEvent) {
        SavingsAdjustTransactionBusinessEvent.Data data = ((SavingsAdjustTransactionBusinessEvent) rawEvent).get();
        SavingsAccountTransaction newTransactionDetail = data.newTransactionDetail();
        return new SavingsAccountTransactionAdjustmentDataV1(toAvro(data.transactionToAdjust()),
                newTransactionDetail == null ? null : toAvro(newTransactionDetail));
    }

    private SavingsAccountTransactionDataV1 toAvro(SavingsAccountTransaction transaction) {
        return mapper.map(service.retrieveSavingsTransaction(transaction.getSavingsAccount().getId(), transaction.getId(),
                transaction.getSavingsAccount().depositAccountType()));
    }

    @Override
    public Class<? extends GenericContainer> getSupportedSchema() {
        return SavingsAccountTransactionAdjustmentDataV1.class;
    }
}
