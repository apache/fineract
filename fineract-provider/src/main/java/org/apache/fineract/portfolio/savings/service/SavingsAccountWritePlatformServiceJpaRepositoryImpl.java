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
package org.apache.fineract.portfolio.savings.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.portfolio.savings.data.SavingsAccountData;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionData;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountCharge;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;

/**
 * Entry point for savings account write operations. The work is delegated to
 * {@link SavingsAccountTransactionWritePlatformService}, {@link SavingsAccountInterestWritePlatformService},
 * {@link SavingsAccountChargeWritePlatformService}, {@link SavingsAccountHoldBlockWritePlatformService} and
 * {@link SavingsAccountLifecycleWritePlatformService}.
 */
@RequiredArgsConstructor
public class SavingsAccountWritePlatformServiceJpaRepositoryImpl implements SavingsAccountWritePlatformService {

    private final SavingsAccountTransactionWritePlatformService savingsAccountTransactionWritePlatformService;
    private final SavingsAccountInterestWritePlatformService savingsAccountInterestWritePlatformService;
    private final SavingsAccountChargeWritePlatformService savingsAccountChargeWritePlatformService;
    private final SavingsAccountHoldBlockWritePlatformService savingsAccountHoldBlockWritePlatformService;
    private final SavingsAccountLifecycleWritePlatformService savingsAccountLifecycleWritePlatformService;

    @Override
    public CommandProcessingResult gsimActivate(final Long gsimId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.gsimActivate(gsimId, command);
    }

    @Override
    public CommandProcessingResult activate(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.activate(savingsId, command);
    }

    @Override
    public void processPostActiveActions(final SavingsAccount account, final DateTimeFormatter fmt, final Set<Long> existingTransactionIds,
            final Set<Long> existingReversedTransactionIds) {
        this.savingsAccountLifecycleWritePlatformService.processPostActiveActions(account, fmt, existingTransactionIds,
                existingReversedTransactionIds);
    }

    @Override
    public CommandProcessingResult gsimDeposit(final Long gsimId, final JsonCommand command) {
        return this.savingsAccountTransactionWritePlatformService.gsimDeposit(gsimId, command);
    }

    @Override
    public CommandProcessingResult deposit(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountTransactionWritePlatformService.deposit(savingsId, command);
    }

    @Override
    public CommandProcessingResult withdrawal(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountTransactionWritePlatformService.withdrawal(savingsId, command);
    }

    @Override
    public CommandProcessingResult forceWithdrawal(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountTransactionWritePlatformService.forceWithdrawal(savingsId, command);
    }

    @Override
    public CommandProcessingResult applyAnnualFee(final Long savingsAccountChargeId, final Long accountId) {
        return this.savingsAccountChargeWritePlatformService.applyAnnualFee(savingsAccountChargeId, accountId);
    }

    @Override
    public CommandProcessingResult calculateInterest(final Long savingsId) {
        return this.savingsAccountInterestWritePlatformService.calculateInterest(savingsId);
    }

    @Override
    public CommandProcessingResult postInterest(final JsonCommand command) {
        return this.savingsAccountInterestWritePlatformService.postInterest(command);
    }

    @Override
    public void postInterest(final SavingsAccount account, final boolean postInterestAs, final LocalDate transactionDate,
            final boolean backdatedTxnsAllowedTill) {
        this.savingsAccountInterestWritePlatformService.postInterest(account, postInterestAs, transactionDate, backdatedTxnsAllowedTill);
    }

    @Override
    public SavingsAccountData postInterest(final SavingsAccountData savingsAccountData, final boolean postInterestAs,
            final LocalDate transactionDate, final boolean backdatedTxnsAllowedTill) {
        return this.savingsAccountInterestWritePlatformService.postInterest(savingsAccountData, postInterestAs, transactionDate,
                backdatedTxnsAllowedTill);
    }

    public void selectAccountId(final SavingsAccountTransactionData accountTransaction, final SavingsAccountData savingsAccountData) {
        this.savingsAccountInterestWritePlatformService.selectAccountId(accountTransaction, savingsAccountData);
    }

    @Override
    public CommandProcessingResult reverseTransaction(final Long savingsId, final Long transactionId,
            final boolean allowAccountTransferModification, final JsonCommand command) {
        return this.savingsAccountTransactionWritePlatformService.reverseTransaction(savingsId, transactionId,
                allowAccountTransferModification, command);
    }

    @Override
    public CommandProcessingResult undoTransaction(final Long savingsId, final Long transactionId,
            final boolean allowAccountTransferModification) {
        return this.savingsAccountTransactionWritePlatformService.undoTransaction(savingsId, transactionId,
                allowAccountTransferModification);
    }

    @Override
    public CommandProcessingResult adjustSavingsTransaction(final Long savingsId, final Long transactionId, final JsonCommand command) {
        return this.savingsAccountTransactionWritePlatformService.adjustSavingsTransaction(savingsId, transactionId, command);
    }

    @Override
    public CommandProcessingResult bulkGSIMClose(final Long gsimId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.bulkGSIMClose(gsimId, command);
    }

    @Override
    public CommandProcessingResult close(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.close(savingsId, command);
    }

    @Override
    public SavingsAccountTransaction initiateSavingsTransfer(final SavingsAccount savingsAccount, final LocalDate transferDate) {
        return this.savingsAccountLifecycleWritePlatformService.initiateSavingsTransfer(savingsAccount, transferDate);
    }

    @Override
    public SavingsAccountTransaction withdrawSavingsTransfer(final SavingsAccount savingsAccount, final LocalDate transferDate) {
        return this.savingsAccountLifecycleWritePlatformService.withdrawSavingsTransfer(savingsAccount, transferDate);
    }

    @Override
    public void rejectSavingsTransfer(final SavingsAccount savingsAccount) {
        this.savingsAccountLifecycleWritePlatformService.rejectSavingsTransfer(savingsAccount);
    }

    @Override
    public SavingsAccountTransaction acceptSavingsTransfer(final SavingsAccount savingsAccount, final LocalDate transferDate,
            final Office acceptedInOffice, final Staff fieldOfficer) {
        return this.savingsAccountLifecycleWritePlatformService.acceptSavingsTransfer(savingsAccount, transferDate, acceptedInOffice,
                fieldOfficer);
    }

    @Override
    public CommandProcessingResult addSavingsAccountCharge(final JsonCommand command) {
        return this.savingsAccountChargeWritePlatformService.addSavingsAccountCharge(command);
    }

    @Override
    public CommandProcessingResult updateSavingsAccountCharge(final JsonCommand command) {
        return this.savingsAccountChargeWritePlatformService.updateSavingsAccountCharge(command);
    }

    @Override
    public CommandProcessingResult waiveCharge(final Long savingsAccountId, final Long savingsAccountChargeId) {
        return this.savingsAccountChargeWritePlatformService.waiveCharge(savingsAccountId, savingsAccountChargeId);
    }

    @Override
    public CommandProcessingResult deleteSavingsAccountCharge(final Long savingsAccountId, final Long savingsAccountChargeId,
            final JsonCommand command) {
        return this.savingsAccountChargeWritePlatformService.deleteSavingsAccountCharge(savingsAccountId, savingsAccountChargeId, command);
    }

    @Override
    public CommandProcessingResult payCharge(final Long savingsAccountId, final Long savingsAccountChargeId, final JsonCommand command) {
        return this.savingsAccountChargeWritePlatformService.payCharge(savingsAccountId, savingsAccountChargeId, command);
    }

    @Override
    public LocalDate applyChargeDue(final Long savingsAccountChargeId, final Long accountId) {
        return this.savingsAccountChargeWritePlatformService.applyChargeDue(savingsAccountChargeId, accountId);
    }

    @Override
    public void applyChargeDue(final SavingsAccount account, final SavingsAccountCharge charge) {
        this.savingsAccountChargeWritePlatformService.applyChargeDue(account, charge);
    }

    @Override
    public void applyAnnualFee(final SavingsAccount account, final SavingsAccountCharge charge) {
        this.savingsAccountChargeWritePlatformService.applyAnnualFee(account, charge);
    }

    @Override
    public CommandProcessingResult inactivateCharge(final Long savingsAccountId, final Long savingsAccountChargeId) {
        return this.savingsAccountChargeWritePlatformService.inactivateCharge(savingsAccountId, savingsAccountChargeId);
    }

    @Override
    public CommandProcessingResult assignFieldOfficer(final Long savingsAccountId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.assignFieldOfficer(savingsAccountId, command);
    }

    @Override
    public CommandProcessingResult unassignFieldOfficer(final Long savingsAccountId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.unassignFieldOfficer(savingsAccountId, command);
    }

    @Override
    public CommandProcessingResult modifyWithHoldTax(final Long savingsAccountId, final JsonCommand command) {
        return this.savingsAccountLifecycleWritePlatformService.modifyWithHoldTax(savingsAccountId, command);
    }

    @Override
    public void setSubStatusInactive(final Long savingsId) {
        this.savingsAccountLifecycleWritePlatformService.setSubStatusInactive(savingsId);
    }

    @Override
    public void setSubStatusDormant(final Long savingsId) {
        this.savingsAccountLifecycleWritePlatformService.setSubStatusDormant(savingsId);
    }

    @Override
    public void escheat(final Long savingsId) {
        this.savingsAccountLifecycleWritePlatformService.escheat(savingsId);
    }

    @Override
    public CommandProcessingResult blockAccount(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountHoldBlockWritePlatformService.blockAccount(savingsId, command);
    }

    @Override
    public CommandProcessingResult unblockAccount(final Long savingsId) {
        return this.savingsAccountHoldBlockWritePlatformService.unblockAccount(savingsId);
    }

    @Override
    public CommandProcessingResult holdAmount(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountHoldBlockWritePlatformService.holdAmount(savingsId, command);
    }

    @Override
    public CommandProcessingResult releaseAmount(final Long savingsId, final Long savingsTransactionId, final JsonCommand command) {
        return this.savingsAccountHoldBlockWritePlatformService.releaseAmount(savingsId, savingsTransactionId, command);
    }

    @Override
    public CommandProcessingResult blockCredits(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountHoldBlockWritePlatformService.blockCredits(savingsId, command);
    }

    @Override
    public CommandProcessingResult unblockCredits(final Long savingsId) {
        return this.savingsAccountHoldBlockWritePlatformService.unblockCredits(savingsId);
    }

    @Override
    public CommandProcessingResult blockDebits(final Long savingsId, final JsonCommand command) {
        return this.savingsAccountHoldBlockWritePlatformService.blockDebits(savingsId, command);
    }

    @Override
    public CommandProcessingResult unblockDebits(final Long savingsId) {
        return this.savingsAccountHoldBlockWritePlatformService.unblockDebits(savingsId);
    }
}
