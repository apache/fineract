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
package org.apache.fineract.accounting.journalentry.data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

@RequiredArgsConstructor
@Getter
public class LoanTransactionDTO {

    private final Long officeId;
    private final Long paymentTypeId;
    private final String transactionId;
    private final LocalDate transactionDate;
    private final LoanTransactionTypeDTO transactionType;

    private final BigDecimal amount;

    /*** Breakup of amounts in case of repayments **/
    private final BigDecimal principal;
    private final BigDecimal interest;
    private final BigDecimal fees;
    private final BigDecimal penalties;
    private final BigDecimal overPayment;

    /*** Boolean values determines if the transaction is reversed ***/
    private final boolean reversed;

    /** Breakdowns of fees and penalties this Transaction pays **/
    private final List<ChargePaymentDTO> penaltyPayments;
    private final List<ChargePaymentDTO> feePayments;

    private final boolean isAccountTransfer;

    @Setter
    private boolean isLoanToLoanTransfer;

    private final String chargeRefundChargeType;
    private final LoanChargeDTO loanChargeDTO;

    /** In case chargeback and overpayment the below field contains the distribution payment **/
    private final BigDecimal principalPaid;
    private final BigDecimal interestPaid;
    private final BigDecimal feePaid;
    private final BigDecimal penaltyPaid;

    /** Used by accounting processors to split the fee income credit into net income + tax liability entries */
    @Setter
    private List<ChargeTaxPaymentDTO> chargeTaxPayments = new ArrayList<>();

    /** Still-deferred part of a new amortized waiver or refund. Null keeps the earlier full-amount waiver journals. */
    @Setter
    private BigDecimal unrecognizedIncomePortion;

    /** Part of the recognized income of a refund that the amortization credited to interest income. */
    @Setter
    private BigDecimal recognizedInterestIncomePortion;
}
