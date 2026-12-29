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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanWritePlatformServiceImpl implements WorkingCapitalLoanWritePlatformService {

    private final WorkingCapitalLoanApprovalWriteService approvalWriteService;
    private final WorkingCapitalLoanPeriodPaymentRateWriteService periodPaymentRateWriteService;
    private final WorkingCapitalLoanDisbursementWriteService disbursementWriteService;
    private final WorkingCapitalLoanTransactionWriteService transactionWriteService;
    private final WorkingCapitalLoanTransactionAdjustmentWriteService transactionAdjustmentWriteService;

    @Override
    public CommandProcessingResult approveApplication(final Long loanId, final JsonCommand command) {
        return this.approvalWriteService.approveApplication(loanId, command);
    }

    @Override
    public CommandProcessingResult undoApplicationApproval(final Long loanId, final JsonCommand command) {
        return this.approvalWriteService.undoApplicationApproval(loanId, command);
    }

    @Override
    public CommandProcessingResult rejectApplication(final Long loanId, final JsonCommand command) {
        return this.approvalWriteService.rejectApplication(loanId, command);
    }

    @Transactional
    @Override
    public CommandProcessingResult disburseLoan(final Long loanId, final JsonCommand command) {
        return this.disbursementWriteService.disburseLoan(loanId, command);
    }

    @Override
    public CommandProcessingResult undoDisbursal(final Long loanId, final JsonCommand command) {
        return this.disbursementWriteService.undoDisbursal(loanId, command);
    }

    @Override
    public CommandProcessingResult makeDiscountFee(final Long loanId, final JsonCommand command) {
        return this.disbursementWriteService.makeDiscountFee(loanId, command);
    }

    @Override
    public CommandProcessingResult makeDiscountFeeForDisbursement(final Long loanId, final Long disbursementTransactionId,
            final JsonCommand command) {
        return this.disbursementWriteService.makeDiscountFeeForDisbursement(loanId, disbursementTransactionId, command);
    }

    @Override
    public CommandProcessingResult makeDiscountFeeAdjustment(final Long loanId, final JsonCommand command) {
        return this.disbursementWriteService.makeDiscountFeeAdjustment(loanId, command);
    }

    @Override
    public CommandProcessingResult makeDiscountFeeAdjustmentForDiscountFee(final Long loanId, final Long discountFeeTransactionId,
            final JsonCommand command) {
        return this.disbursementWriteService.makeDiscountFeeAdjustmentForDiscountFee(loanId, discountFeeTransactionId, command);
    }

    @Override
    public CommandProcessingResult undoTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        return this.transactionAdjustmentWriteService.undoTransaction(loanId, transactionId, command);
    }

    @Override
    public CommandProcessingResult adjustByDeltaTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        return this.transactionAdjustmentWriteService.adjustByDeltaTransaction(loanId, transactionId, command);
    }

    @Override
    public CommandProcessingResult adjustTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        return this.transactionAdjustmentWriteService.adjustTransaction(loanId, transactionId, command);
    }

    @Override
    public CommandProcessingResult makeRepayment(final Long loanId, final JsonCommand command) {
        return this.transactionWriteService.makeRepayment(loanId, command);
    }

    @Override
    public CommandProcessingResult creditBalanceRefund(final Long loanId, final JsonCommand command) {
        return this.transactionWriteService.creditBalanceRefund(loanId, command);
    }

    @Override
    public CommandProcessingResult chargebackTransaction(final Long loanId, final Long transactionId, final JsonCommand command) {
        return this.transactionWriteService.chargebackTransaction(loanId, transactionId, command);
    }

    @Override
    @Transactional
    public CommandProcessingResult updatePeriodPaymentRate(final Long loanId, final JsonCommand command) {
        return this.periodPaymentRateWriteService.updatePeriodPaymentRate(loanId, command);
    }

    @Override
    public CommandProcessingResult makeGoodwillCredit(final Long loanId, final JsonCommand command) {
        return this.transactionWriteService.makeGoodwillCredit(loanId, command);
    }

    @Override
    public CommandProcessingResult makePayoutRefund(final Long loanId, final JsonCommand command) {
        return this.transactionWriteService.makePayoutRefund(loanId, command);
    }
}
