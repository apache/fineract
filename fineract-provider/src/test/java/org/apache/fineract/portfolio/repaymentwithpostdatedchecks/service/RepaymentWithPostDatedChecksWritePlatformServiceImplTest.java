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
package org.apache.fineract.portfolio.repaymentwithpostdatedchecks.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.data.PostDatedChecksStatus;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecks;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecksRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RepaymentWithPostDatedChecksWritePlatformServiceImplTest {

    private static final Long CHECK_ID = 7L;
    private static final Long LOAN_ID = 3L;

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();

    @Mock
    private PostDatedChecksRepository postDatedChecksRepository;

    @Mock
    private LoanRepository loanRepository;

    private RepaymentWithPostDatedChecksWritePlatformServiceImpl underTest;

    @BeforeEach
    void setUp() {
        underTest = new RepaymentWithPostDatedChecksWritePlatformServiceImpl(postDatedChecksRepository, fromJsonHelper, loanRepository);
    }

    @Test
    void bouncedCheckIsReplacedByAPendingCheck() {
        final Loan loan = mock(Loan.class);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loanRepository.findById(LOAN_ID)).thenReturn(Optional.of(loan));
        final PostDatedChecks bouncedCheck = PostDatedChecks.instanceOf(1L, "Bank", BigDecimal.TEN, installment, loan, 100L);
        when(postDatedChecksRepository.findById(CHECK_ID)).thenReturn(Optional.of(bouncedCheck));

        final JsonCommand command = mock(JsonCommand.class);
        when(command.entityId()).thenReturn(CHECK_ID);
        when(command.getLoanId()).thenReturn(LOAN_ID);
        when(command.parameterExists("locale")).thenReturn(true);
        when(command.json()).thenReturn("""
                {"name": "Bank", "amount": 10, "accountNo": 1, "checkNo": 101, "installmentId": 1, "locale": "en"}""");

        underTest.bouncePostDatedChecks(command);

        final ArgumentCaptor<PostDatedChecks> replacement = ArgumentCaptor.forClass(PostDatedChecks.class);
        verify(postDatedChecksRepository).saveAndFlush(replacement.capture());
        assertEquals(PostDatedChecksStatus.POST_DATED_CHECKS_BOUNCED, bouncedCheck.getStatus());
        assertEquals(101L, replacement.getValue().getCheckNo());
        assertEquals(PostDatedChecksStatus.POST_DATED_CHECKS_PENDING, replacement.getValue().getStatus());
    }

    @Test
    void updatePostDatedChecksMapsNameParameterToBankNameChangeKeyAndPreservesUnchangedFields() {
        final PostDatedChecks existing = createExistingCheck();
        when(postDatedChecksRepository.findById(5L)).thenReturn(Optional.of(existing));

        final String json = """
                {
                  "name": "National Bank",
                  "amount": 1200.50,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(5L, json);

        final CommandProcessingResult result = underTest.updatePostDatedChecks(command);

        assertEquals("National Bank", result.getChanges().get("bankName"));
        assertEquals("National Bank", existing.getBankName());
        assertEquals(0, BigDecimal.valueOf(1200.50).compareTo((BigDecimal) result.getChanges().get("amount")));
        assertEquals(0, BigDecimal.valueOf(1200.50).compareTo(existing.getAmount()));
        assertEquals(111222L, existing.getAccountNo());
        assertNull(result.getChanges().get("accountNo"));
        verify(postDatedChecksRepository).saveAndFlush(existing);
    }

    @Test
    void updatePostDatedChecksRecordsNoChangesWhenSubmittedValuesMatchExistingState() {
        final PostDatedChecks existing = createExistingCheck();
        when(postDatedChecksRepository.findById(5L)).thenReturn(Optional.of(existing));

        final String json = """
                {
                  "name": "Initial Bank",
                  "amount": 500,
                  "accountNo": 111222,
                  "locale": "en"
                }
                """;
        final JsonCommand command = createCommand(5L, json);

        final CommandProcessingResult result = underTest.updatePostDatedChecks(command);

        assertNull(result.getChanges());
        verify(postDatedChecksRepository).saveAndFlush(existing);
    }

    private PostDatedChecks createExistingCheck() {
        final Loan loan = mock(Loan.class);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(LocalDate.of(2025, 7, 1));
        return PostDatedChecks.instanceOf(111222L, "Initial Bank", BigDecimal.valueOf(500), installment, loan, 333444L);
    }

    private JsonCommand createCommand(final Long entityId, final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), fromJsonHelper, "POSTDATEDCHECKS", entityId, null, null, null, null,
                null, null, "/loans/1/postdatedchecks/5", null, null, null, null, null);
    }
}
