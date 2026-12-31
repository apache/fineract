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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.NotImplementedException;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanTransactionHelperTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 3, 15);

    @Mock
    private PaymentDetailWritePlatformService paymentDetailService;
    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;

    @InjectMocks
    private WorkingCapitalLoanTransactionHelper transactionHelper;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void createAndPersistPaymentDetailFromCommand_returnsNullForJsonNull() {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.jsonElement(WorkingCapitalLoanConstants.paymentDetailsParamName)).thenReturn(JsonNull.INSTANCE);

        final PaymentDetail result = transactionHelper.createAndPersistPaymentDetailFromCommand(command, new HashMap<>());

        assertThat(result).isNull();
        verifyNoInteractions(paymentDetailService);
    }

    @Test
    void createAndPersistPaymentDetailFromCommand_usesNestedObjectWhenPresent() {
        final JsonCommand command = mock(JsonCommand.class);
        final PaymentDetail expected = mock(PaymentDetail.class);
        final Map<String, Object> changes = new HashMap<>();
        final JsonObject nested = new JsonObject();
        nested.addProperty("paymentTypeId", 1L);
        ReflectionTestUtils.setField(command, "fromApiJsonHelper", new FromJsonHelper());
        when(command.jsonElement(WorkingCapitalLoanConstants.paymentDetailsParamName)).thenReturn(nested);
        when(paymentDetailService.createPaymentDetail(any(JsonCommand.class), eq(changes))).thenReturn(expected);

        final PaymentDetail result = transactionHelper.createAndPersistPaymentDetailFromCommand(command, changes);

        assertThat(result).isSameAs(expected);
        verify(paymentDetailService).createPaymentDetail(any(JsonCommand.class), eq(changes));
    }

    @Test
    void saveNewTransactionRelation_addsRelationAndFlushes() {
        final WorkingCapitalLoanTransaction fromTxn = mock(WorkingCapitalLoanTransaction.class);
        final WorkingCapitalLoanTransaction toTxn = mock(WorkingCapitalLoanTransaction.class);
        final Set<WorkingCapitalLoanTransactionRelation> relations = new HashSet<>();
        when(fromTxn.getLoanTransactionRelations()).thenReturn(relations);

        transactionHelper.saveNewTransactionRelation(fromTxn, toTxn, LoanTransactionRelationTypeEnum.RELATED);

        assertThat(relations).hasSize(1);
        verify(transactionRepository).saveAndFlush(fromTxn);
    }

    @Test
    void resolveNewTransaction_buildsSupportedTypesAndRejectsUnsupported() {
        final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);
        final ExternalId externalId = ExternalId.generate();

        assertThat(transactionHelper
                .resolveNewTransaction(LoanTransactionType.REPAYMENT, loan, BigDecimal.TEN, null, BUSINESS_DATE, null, externalId)
                .getTransactionType()).isEqualTo(LoanTransactionType.REPAYMENT);
        assertThat(transactionHelper
                .resolveNewTransaction(LoanTransactionType.GOODWILL_CREDIT, loan, BigDecimal.TEN, null, BUSINESS_DATE, null, externalId)
                .getTransactionType()).isEqualTo(LoanTransactionType.GOODWILL_CREDIT);
        assertThat(transactionHelper
                .resolveNewTransaction(LoanTransactionType.PAYOUT_REFUND, loan, BigDecimal.TEN, null, BUSINESS_DATE, null, externalId)
                .getTransactionType()).isEqualTo(LoanTransactionType.PAYOUT_REFUND);
        assertThat(transactionHelper
                .resolveNewTransaction(LoanTransactionType.CHARGE_ADJUSTMENT, loan, BigDecimal.TEN, null, BUSINESS_DATE, null, externalId)
                .getTransactionType()).isEqualTo(LoanTransactionType.CHARGE_ADJUSTMENT);

        assertThatThrownBy(() -> transactionHelper.resolveNewTransaction(LoanTransactionType.ACCRUAL, loan, BigDecimal.TEN, null,
                BUSINESS_DATE, null, externalId)).isInstanceOf(NotImplementedException.class);
    }

    @Test
    void markReversed_setsReversedFieldsAndExternalId() {
        final WorkingCapitalLoanTransaction txn = mock(WorkingCapitalLoanTransaction.class);

        transactionHelper.markReversed(txn);

        verify(txn).setReversed(true);
        verify(txn).setReversedOnDate(BUSINESS_DATE);
        verify(txn).setReversalExternalId(any(ExternalId.class));
    }
}
