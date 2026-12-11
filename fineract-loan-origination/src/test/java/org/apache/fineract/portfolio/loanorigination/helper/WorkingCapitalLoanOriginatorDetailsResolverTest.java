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
package org.apache.fineract.portfolio.loanorigination.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.avro.loan.v1.OriginatorDetailsV1;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.portfolio.loanorigination.domain.LoanOriginator;
import org.apache.fineract.portfolio.loanorigination.domain.LoanOriginatorStatus;
import org.apache.fineract.portfolio.loanorigination.domain.WorkingCapitalLoanOriginatorMapping;
import org.apache.fineract.portfolio.loanorigination.domain.WorkingCapitalLoanOriginatorMappingRepository;
import org.apache.fineract.portfolio.loanorigination.enricher.LoanOriginatorAvroMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanOriginatorDetailsResolverTest {

    private static final Long LOAN_ID = 1L;

    @Mock
    private WorkingCapitalLoanOriginatorMappingRepository workingCapitalLoanOriginatorMappingRepository;

    @Mock
    private LoanOriginatorAvroMapper loanOriginatorAvroMapper;

    @InjectMocks
    private WorkingCapitalLoanOriginatorDetailsResolver resolver;

    @Test
    void testResolveOriginatorDetails_WithMultipleOriginators() {
        final LoanOriginator originator1 = createTestOriginator(1L, "test-originator-1");
        final LoanOriginator originator2 = createTestOriginator(2L, "test-originator-2");
        final OriginatorDetailsV1 details1 = createOriginatorDetailsV1(1L, "test-originator-1");
        final OriginatorDetailsV1 details2 = createOriginatorDetailsV1(2L, "test-originator-2");
        when(workingCapitalLoanOriginatorMappingRepository.findByLoanIdWithOriginator(LOAN_ID))
                .thenReturn(List.of(WorkingCapitalLoanOriginatorMapping.create(LOAN_ID, originator1),
                        WorkingCapitalLoanOriginatorMapping.create(LOAN_ID, originator2)));
        when(loanOriginatorAvroMapper.toAvro(originator1)).thenReturn(details1);
        when(loanOriginatorAvroMapper.toAvro(originator2)).thenReturn(details2);

        final List<OriginatorDetailsV1> result = resolver.resolveOriginatorDetails(LOAN_ID);

        assertEquals(List.of(details1, details2), result);
    }

    @Test
    void testResolveOriginatorDetails_SkipsNullOriginatorAndNullAvro() {
        final LoanOriginator originator1 = createTestOriginator(1L, "test-originator-1");
        final LoanOriginator originator2 = createTestOriginator(2L, "test-originator-2");
        final OriginatorDetailsV1 details2 = createOriginatorDetailsV1(2L, "test-originator-2");
        when(workingCapitalLoanOriginatorMappingRepository.findByLoanIdWithOriginator(LOAN_ID)).thenReturn(List.of(
                WorkingCapitalLoanOriginatorMapping.create(LOAN_ID, null), WorkingCapitalLoanOriginatorMapping.create(LOAN_ID, originator1),
                WorkingCapitalLoanOriginatorMapping.create(LOAN_ID, originator2)));
        when(loanOriginatorAvroMapper.toAvro(originator1)).thenReturn(null);
        when(loanOriginatorAvroMapper.toAvro(originator2)).thenReturn(details2);

        final List<OriginatorDetailsV1> result = resolver.resolveOriginatorDetails(LOAN_ID);

        assertEquals(List.of(details2), result);
    }

    @Test
    void testResolveOriginatorDetails_NoMappings() {
        when(workingCapitalLoanOriginatorMappingRepository.findByLoanIdWithOriginator(LOAN_ID)).thenReturn(List.of());

        final List<OriginatorDetailsV1> result = resolver.resolveOriginatorDetails(LOAN_ID);

        assertTrue(result.isEmpty());
        verify(loanOriginatorAvroMapper, never()).toAvro(any());
    }

    @Test
    void testResolveOriginatorDetails_NullMappings() {
        when(workingCapitalLoanOriginatorMappingRepository.findByLoanIdWithOriginator(LOAN_ID)).thenReturn(null);

        final List<OriginatorDetailsV1> result = resolver.resolveOriginatorDetails(LOAN_ID);

        assertTrue(result.isEmpty());
        verify(loanOriginatorAvroMapper, never()).toAvro(any());
    }

    private LoanOriginator createTestOriginator(final Long id, final String externalId) {
        final LoanOriginator originator = LoanOriginator.create(new ExternalId(externalId), "Originator " + id, LoanOriginatorStatus.ACTIVE,
                null, null);
        originator.setId(id);
        return originator;
    }

    private OriginatorDetailsV1 createOriginatorDetailsV1(final Long id, final String externalId) {
        return OriginatorDetailsV1.newBuilder().setId(id).setExternalId(externalId).setName("Originator " + id).setStatus("ACTIVE")
                .setOriginatorType(null).setChannelType(null).build();
    }
}
