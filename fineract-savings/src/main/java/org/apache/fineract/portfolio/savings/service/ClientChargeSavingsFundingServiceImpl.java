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
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.client.contract.ClientChargeSavingsFundingService;
import org.apache.fineract.portfolio.client.exception.ClientNotActiveException;
import org.apache.fineract.portfolio.group.exception.GroupNotActiveException;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.SavingsTransactionBooleanValues;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountTransactionNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ClientChargeSavingsFundingServiceImpl implements ClientChargeSavingsFundingService {

    private final PlatformSecurityContext context;
    private final SavingsAccountAssembler savingsAccountAssembler;
    private final SavingsAccountDomainService savingsAccountDomainService;

    private final SavingsAccountTransactionRepository savingsAccountTransactionRepository;
    private final SavingsAccountWritePlatformService savingsAccountWritePlatformService;

    @Override
    public void lockAccount(Long savingsAccountId) {
        savingsAccountAssembler.lockInIdOrder(savingsAccountId);
    }

    @Override
    public Long withdraw(Long savingsAccountId, Long chargeOfficeId, String chargeCurrency, boolean chargeAccountingEnabled, Money amount,
            LocalDate date, DateTimeFormatter formatter) {
        context.authenticatedUser().validateHasPermissionTo("WITHDRAWAL_SAVINGSACCOUNT");
        SavingsAccount account = savingsAccountAssembler.assembleFromInUserScope(savingsAccountId, false);
        if (account.getClient() != null && account.getClient().isNotActive()) {
            throw new ClientNotActiveException(account.getClient().getId());
        }
        if (account.group() != null && account.group().isNotActive()) {
            throw new GroupNotActiveException(account.group().getId());
        }
        validateFunding(account, chargeOfficeId, chargeCurrency, chargeAccountingEnabled);
        SavingsTransactionBooleanValues values = new SavingsTransactionBooleanValues(true, true,
                account.isWithdrawalFeeApplicableForTransfer(), false, false);
        return savingsAccountDomainService.handleWithdrawal(account, formatter, date, amount.getAmount(), null, values, false).getId();
    }

    @Override
    public void lockForUndo(Long savingsTransactionId) {
        context.authenticatedUser().validateHasPermissionTo("UNDOTRANSACTION_SAVINGSACCOUNT");
        Long savingsId = fundingAccountId(savingsTransactionId);
        savingsAccountAssembler.lockInIdOrder(savingsId);
        savingsAccountAssembler.assembleFromInUserScope(savingsId, false);
    }

    @Override
    public void undo(Long savingsTransactionId) {
        context.authenticatedUser().validateHasPermissionTo("UNDOTRANSACTION_SAVINGSACCOUNT");
        Long savingsId = fundingAccountId(savingsTransactionId);
        savingsAccountAssembler.assembleFromInUserScope(savingsId, false);
        savingsAccountWritePlatformService.undoTransaction(savingsId, savingsTransactionId, true);
    }

    private Long fundingAccountId(Long savingsTransactionId) {
        return savingsAccountTransactionRepository.findById(savingsTransactionId)
                .orElseThrow(() -> new SavingsAccountTransactionNotFoundException(null, savingsTransactionId)).getSavingsAccount().getId();
    }

    static void validateFunding(SavingsAccount account, Long chargeOfficeId, String chargeCurrency, boolean chargeAccountingEnabled) {
        if (account.depositAccountType() != DepositAccountType.SAVINGS_DEPOSIT) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.charge.savings.account.type.invalid",
                    "Only savings deposit accounts can fund client charge payments");
        }
        if (!account.getCurrency().getCode().equals(chargeCurrency)) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.charge.savings.currency.mismatch",
                    "The savings account and client charge must have the same currency");
        }
        if (!account.officeId().equals(chargeOfficeId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.charge.savings.cross.office.not.supported",
                    "Savings-funded client charge payments between offices are not supported");
        }
        boolean savingsAccounting = Boolean.TRUE.equals(account.isCashBasedAccountingEnabledOnSavingsProduct())
                || Boolean.TRUE.equals(account.isAccrualBasedAccountingEnabledOnSavingsProduct());
        if (savingsAccounting != chargeAccountingEnabled) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.charge.savings.accounting.mismatch",
                    "Accounting must be enabled on both the savings product and client charge, or disabled on both");
        }
    }
}
