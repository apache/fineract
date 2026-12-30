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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO for Working Capital Loan balance (running balances).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkingCapitalLoanBalanceData implements Serializable {

    private Long id;
    private BigDecimal principal;
    private BigDecimal principalPaid;
    private BigDecimal principalAdjustment;
    private BigDecimal principalChargedBack;
    private BigDecimal principalOutstanding;
    private BigDecimal fee;
    private BigDecimal feeChargedBack;
    private BigDecimal feePaid;
    private BigDecimal feeOutstanding;
    private BigDecimal penalty;
    private BigDecimal penaltyChargedBack;
    private BigDecimal penaltyPaid;
    private BigDecimal penaltyOutstanding;
    /**
     * Portions moved out of the outstanding balance by a write-off. Without them the exposed figures cannot be
     * reconciled: {@code principalOutstanding} already nets these off, so a written-off loan reports a gross principal
     * and a zero outstanding with nothing in between to explain the difference.
     */
    private BigDecimal principalWrittenOff;
    private BigDecimal feeWrittenOff;
    private BigDecimal penaltyWrittenOff;
    private BigDecimal totalWrittenOff;
    /** Collected on the loan after it was written off. Recovery income; it does not reduce {@code totalWrittenOff}. */
    private BigDecimal totalRecovered;
    /** What is still recoverable: {@code totalWrittenOff - totalRecovered}. Caps the next recovery payment. */
    private BigDecimal writtenOffOutstanding;
    /**
     * Netted off {@code feeOutstanding} and {@code penaltyOutstanding} like the written-off portions, for the same
     * reconciliation.
     */
    private BigDecimal feeWaived;
    private BigDecimal penaltyWaived;
    private BigDecimal realizedIncomeFromDiscountFee;
    private BigDecimal unrealizedIncomeFromDiscountFee;
    private BigDecimal overpaymentAmount;
    private BigDecimal totalExpectedRepayment;
    private BigDecimal totalRepayment;
    private BigDecimal totalOutstanding;
    private BigDecimal totalDisbursement;
    private BigDecimal totalDiscountFee;
    private BigDecimal totalDiscountFeeAdjustment;
    private BigDecimal breachPastDueAmount;
}
