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
package org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.junit.jupiter.api.Test;

class PostDatedChecksTest {

    @Test
    void updatesPostDatedCheckTypedFields() {
        final Loan loan = mock(Loan.class);
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        final LocalDate dueDate = LocalDate.of(2025, 6, 15);
        when(installment.getDueDate()).thenReturn(dueDate);

        final PostDatedChecks checks = PostDatedChecks.instanceOf(1001L, "First Bank", BigDecimal.valueOf(500), installment, loan, 9001L);

        assertEquals(dueDate, checks.getRepaymentDate());

        checks.updateAmount(BigDecimal.valueOf(750));
        checks.updateBankName("Second Bank");
        checks.updateAccountNo(2002L);
        checks.updateCheckNo(9002L);

        assertEquals(0, BigDecimal.valueOf(750).compareTo(checks.getAmount()));
        assertEquals("Second Bank", checks.getBankName());
        assertEquals(2002L, checks.getAccountNo());
        assertEquals(9002L, checks.getCheckNo());
    }
}
