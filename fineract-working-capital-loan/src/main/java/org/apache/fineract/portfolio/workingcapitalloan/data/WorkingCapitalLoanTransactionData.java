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
package org.apache.fineract.portfolio.workingcapitalloan.data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionEnumData;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionRelationData;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkingCapitalLoanTransactionData implements Serializable {

    private Long id;
    private Long wcLoanId;
    private ExternalId externalLoanId;
    private CurrencyData currency;
    private LoanTransactionEnumData type;
    private LocalDate transactionDate;
    private LocalDate submittedOnDate;
    private BigDecimal transactionAmount;
    private ExternalId externalId;
    private Boolean reversed;
    private ExternalId reversalExternalId;
    private LocalDate reversedOnDate;

    private CodeValueData classification;
    private PaymentDetailData paymentDetailData;
    // Portions from allocation (principal, fee, penalty).
    private BigDecimal principalPortion;
    private BigDecimal feeChargesPortion;
    private BigDecimal penaltyChargesPortion;
    private BigDecimal overpaymentPortion;
    private List<WorkingCapitalLoanChargePaidByData> chargePaidByList;
    // Links from this transaction to another transaction or a charge, e.g. a chargeback to the repayment it charges
    // back.
    private List<LoanTransactionRelationData> transactionRelations;
}
