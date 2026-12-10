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
package org.apache.fineract.portfolio.loanorigination.enricher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.avro.loan.v1.LoanTransactionAdjustmentDataV1;
import org.apache.fineract.avro.loan.v1.OriginatorDetailsV1;
import org.apache.fineract.avro.workingcapitalloan.v1.WorkingCapitalLoanTransactionAdjustmentDataV1;
import org.apache.fineract.avro.workingcapitalloan.v1.WorkingCapitalLoanTransactionDataV1;
import org.apache.fineract.portfolio.loanorigination.helper.WorkingCapitalLoanOriginatorDetailsResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanTransactionAdjustmentDataV1OriginatorEnricherTest {

    private static final Long LOAN_ID = 1L;

    @Mock
    private WorkingCapitalLoanOriginatorDetailsResolver workingCapitalLoanOriginatorDetailsResolver;

    @InjectMocks
    private WorkingCapitalLoanTransactionAdjustmentDataV1OriginatorEnricher enricher;

    private WorkingCapitalLoanTransactionAdjustmentDataV1 adjustmentData;
    private WorkingCapitalLoanTransactionDataV1 transactionToAdjust;
    private WorkingCapitalLoanTransactionDataV1 newTransactionDetail;

    @BeforeEach
    void setUp() {
        transactionToAdjust = new WorkingCapitalLoanTransactionDataV1();
        transactionToAdjust.setWcLoanId(LOAN_ID);
        newTransactionDetail = new WorkingCapitalLoanTransactionDataV1();
        adjustmentData = new WorkingCapitalLoanTransactionAdjustmentDataV1();
        adjustmentData.setTransactionToAdjust(transactionToAdjust);
        adjustmentData.setNewTransactionDetail(newTransactionDetail);
    }

    @Test
    void testIsDataTypeSupported() {
        assertTrue(enricher.isDataTypeSupported(WorkingCapitalLoanTransactionAdjustmentDataV1.class));
        assertFalse(enricher.isDataTypeSupported(LoanTransactionAdjustmentDataV1.class));
        assertFalse(enricher.isDataTypeSupported(WorkingCapitalLoanTransactionDataV1.class));
    }

    @Test
    void testEnrich_WithOriginators() {
        final List<OriginatorDetailsV1> originators = List.of(originator(1L, "test-originator-1"), originator(2L, "test-originator-2"));
        when(workingCapitalLoanOriginatorDetailsResolver.resolveOriginatorDetails(LOAN_ID)).thenReturn(originators);

        enricher.enrich(adjustmentData);

        assertEquals(originators, transactionToAdjust.getOriginators());
        assertEquals(originators, newTransactionDetail.getOriginators());
    }

    @Test
    void testEnrich_WithOriginators_NullNewTransactionDetail() {
        adjustmentData.setNewTransactionDetail(null);
        final List<OriginatorDetailsV1> originators = List.of(originator(1L, "test-originator-1"));
        when(workingCapitalLoanOriginatorDetailsResolver.resolveOriginatorDetails(LOAN_ID)).thenReturn(originators);

        enricher.enrich(adjustmentData);

        assertEquals(originators, transactionToAdjust.getOriginators());
        assertNull(adjustmentData.getNewTransactionDetail());
    }

    @Test
    void testEnrich_NoOriginators() {
        when(workingCapitalLoanOriginatorDetailsResolver.resolveOriginatorDetails(LOAN_ID)).thenReturn(List.of());

        enricher.enrich(adjustmentData);

        assertNull(transactionToAdjust.getOriginators());
        assertNull(newTransactionDetail.getOriginators());
    }

    @Test
    void testEnrich_NullTransactionToAdjust() {
        adjustmentData.setTransactionToAdjust(null);

        enricher.enrich(adjustmentData);

        verify(workingCapitalLoanOriginatorDetailsResolver, never()).resolveOriginatorDetails(any());
    }

    @Test
    void testEnrich_NullLoanId() {
        transactionToAdjust.setWcLoanId(null);

        enricher.enrich(adjustmentData);

        verify(workingCapitalLoanOriginatorDetailsResolver, never()).resolveOriginatorDetails(any());
        assertNull(transactionToAdjust.getOriginators());
    }

    private static OriginatorDetailsV1 originator(final Long id, final String externalId) {
        return OriginatorDetailsV1.newBuilder().setId(id).setExternalId(externalId).setName("Originator " + id).setStatus("ACTIVE")
                .setOriginatorType(null).setChannelType(null).build();
    }
}
