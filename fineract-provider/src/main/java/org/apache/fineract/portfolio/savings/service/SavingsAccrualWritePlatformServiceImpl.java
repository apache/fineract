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

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.LocalDateInterval;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.jobs.exception.JobExecutionException;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.SavingsCompoundingInterestPeriodType;
import org.apache.fineract.portfolio.savings.SavingsInterestCalculationDaysInYearType;
import org.apache.fineract.portfolio.savings.SavingsInterestCalculationType;
import org.apache.fineract.portfolio.savings.SavingsPostingInterestPeriodType;
import org.apache.fineract.portfolio.savings.data.SavingsAccrualData;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransaction;
import org.apache.fineract.portfolio.savings.domain.SavingsHelper;
import org.apache.fineract.portfolio.savings.domain.SavingsInterestCalculationUtil;
import org.apache.fineract.portfolio.savings.domain.interest.CompoundInterestValues;
import org.apache.fineract.portfolio.savings.domain.interest.PostingPeriod;
import org.apache.fineract.portfolio.savings.domain.interest.SavingsAccountTransactionDetailsForPostingPeriod;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class SavingsAccrualWritePlatformServiceImpl implements SavingsAccrualWritePlatformService {

    private final SavingsAccountReadPlatformService savingsAccountReadPlatformService;
    private final SavingsAccountAssembler savingsAccountAssembler;
    private final SavingsAccountRepositoryWrapper savingsAccountRepository;
    private final SavingsHelper savingsHelper;
    private final ConfigurationDomainService configurationDomainService;
    private final SavingsAccountDomainService savingsAccountDomainService;
    private final PlatformTransactionManager transactionManager;
    private final GLClosureRepository glClosureRepository;

    @Override
    public void addAccrualEntries(LocalDate tillDate) throws JobExecutionException {
        final List<SavingsAccrualData> savingsAccrualData = savingsAccountReadPlatformService.retrievePeriodicAccrualData(tillDate, null);
        final TransactionTemplate perAccountTransaction = new TransactionTemplate(transactionManager);
        perAccountTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        processAccrualData(savingsAccrualData, tillDate, accrual -> perAccountTransaction.executeWithoutResult(status -> accrual.run()));
    }

    @Transactional
    @Override
    public void addAccrualEntries(SavingsAccount savingsAccount, LocalDate tillDate) throws JobExecutionException {
        final List<SavingsAccrualData> savingsAccrualData = savingsAccountReadPlatformService.retrievePeriodicAccrualData(tillDate,
                savingsAccount);
        processAccrualData(savingsAccrualData, tillDate, Runnable::run);
    }

    private void processAccrualData(final List<SavingsAccrualData> savingsAccrualData, final LocalDate tillDate,
            final Consumer<Runnable> accountProcessor) throws JobExecutionException {
        final Integer financialYearBeginningMonth = configurationDomainService.retrieveFinancialYearBeginningMonth();
        final boolean isSavingsInterestPostingAtCurrentPeriodEnd = this.configurationDomainService
                .isSavingsInterestPostingAtCurrentPeriodEnd();
        final MathContext mc = MoneyHelper.getMathContext();

        List<Throwable> errors = new ArrayList<>();
        for (SavingsAccrualData savingsAccrual : savingsAccrualData) {
            if (savingsAccrual.getDepositType() == DepositAccountType.SAVINGS_DEPOSIT && savingsAccrual.getIsAllowOverdraft()
                    && !savingsAccrual.getIsTypeInterestReceivable()) {
                continue;
            }
            try {
                accountProcessor.accept(() -> addAccrualEntriesFor(savingsAccrual, tillDate, financialYearBeginningMonth,
                        isSavingsInterestPostingAtCurrentPeriodEnd, mc));
            } catch (Exception e) {
                log.error("Failed to add accrual transaction for savings {} : {}", savingsAccrual.getAccountNo(), e.getMessage());
                errors.add(e.getCause() != null ? e.getCause() : e);
            }
        }
        if (!errors.isEmpty()) {
            throw new JobExecutionException(errors);
        }
    }

    void addAccrualEntriesFor(final SavingsAccrualData savingsAccrual, final LocalDate tillDate, final Integer financialYearBeginningMonth,
            final boolean isSavingsInterestPostingAtCurrentPeriodEnd, final MathContext mc) {
        SavingsAccount savingsAccount = savingsAccountAssembler.assembleFrom(savingsAccrual.getId(), false);
        LocalDate fromDate = savingsAccrual.getAccruedTill();
        if (fromDate == null) {
            fromDate = savingsAccount.getActivationDate();
        }
        log.debug("Processing savings account {} from date {} till date {}", savingsAccrual.getAccountNo(), fromDate, tillDate);
        final GLClosure latestGLClosure = glClosureRepository.getLatestGLClosureByBranch(savingsAccount.officeId());
        final LocalDate closedThroughDate = latestGLClosure == null ? null : latestGLClosure.getClosingDate();
        if (closedThroughDate != null && !closedThroughDate.isBefore(tillDate)) {
            log.warn("Skipping accruals for savings account {} from {} to {}: GL closed through {}", savingsAccrual.getAccountNo(),
                    fromDate, tillDate, closedThroughDate);
            return;
        }
        addAccrualTransactions(savingsAccount, fromDate, tillDate, closedThroughDate, financialYearBeginningMonth,
                isSavingsInterestPostingAtCurrentPeriodEnd, mc, null);
    }

    private void addAccrualTransactions(SavingsAccount savingsAccount, final LocalDate fromDate, final LocalDate tillDate,
            final LocalDate closedThroughDate, final Integer financialYearBeginningMonth,
            final boolean isSavingsInterestPostingAtCurrentPeriodEnd, final MathContext mc,
            final Function<LocalDate, String> refNoProvider) {
        final Set<Long> existingTransactionIds = new HashSet<>();
        final Set<Long> existingReversedTransactionIds = new HashSet<>();

        existingTransactionIds.addAll(savingsAccount.findExistingTransactionIds());
        existingReversedTransactionIds.addAll(savingsAccount.findExistingReversedTransactionIds());

        List<LocalDate> postedAsOnTransactionDates = savingsAccount.getManualPostingDates();
        final SavingsPostingInterestPeriodType postingPeriodType = SavingsPostingInterestPeriodType.DAILY;

        final SavingsCompoundingInterestPeriodType compoundingPeriodType = SavingsCompoundingInterestPeriodType
                .fromInt(savingsAccount.getInterestCompoundingPeriodType());

        final SavingsInterestCalculationDaysInYearType daysInYearType = SavingsInterestCalculationDaysInYearType
                .fromInt(savingsAccount.getInterestCalculationDaysInYearType());

        final List<LocalDateInterval> postingPeriodIntervals = SavingsInterestCalculationUtil.determineInterestPostingPeriods(fromDate,
                tillDate, postingPeriodType, financialYearBeginningMonth, postedAsOnTransactionDates);

        final List<PostingPeriod> allPostingPeriods = new ArrayList<>();
        final MonetaryCurrency currency = savingsAccount.getCurrency();
        Money periodStartingBalance = Money.zero(currency);

        final SavingsInterestCalculationType interestCalculationType = SavingsInterestCalculationType
                .fromInt(savingsAccount.getInterestCalculationType());
        final BigDecimal interestRateAsFraction = savingsAccount.getEffectiveInterestRateAsFractionAccrual(mc, tillDate);
        final Collection<Long> interestPostTransactions = this.savingsHelper.fetchPostInterestTransactionIds(savingsAccount.getId());
        boolean isInterestTransfer = false;
        final Money minBalanceForInterestCalculation = Money.of(currency, savingsAccount.getMinBalanceForInterestCalculation());
        List<SavingsAccountTransactionDetailsForPostingPeriod> savingsAccountTransactionDetailsForPostingPeriodList = savingsAccount
                .toSavingsAccountTransactionDetailsForPostingPeriodList();
        for (final LocalDateInterval periodInterval : postingPeriodIntervals) {
            if (DateUtils.isDateInTheFuture(periodInterval.endDate())) {
                continue;
            }
            final boolean isUserPosting = postedAsOnTransactionDates.contains(periodInterval.endDate());

            final PostingPeriod postingPeriod = PostingPeriod.createFrom(periodInterval, periodStartingBalance,
                    savingsAccountTransactionDetailsForPostingPeriodList, currency, compoundingPeriodType, interestCalculationType,
                    interestRateAsFraction, daysInYearType.getValue(), tillDate, interestPostTransactions, isInterestTransfer,
                    minBalanceForInterestCalculation, isSavingsInterestPostingAtCurrentPeriodEnd, isUserPosting,
                    financialYearBeginningMonth);

            postingPeriod.setOverdraftInterestRateAsFraction(
                    savingsAccount.getNominalAnnualInterestRateOverdraft().divide(BigDecimal.valueOf(100), mc));
            periodStartingBalance = postingPeriod.closingBalance();

            allPostingPeriods.add(postingPeriod);
        }
        BigDecimal compoundedInterest = BigDecimal.ZERO;
        BigDecimal unCompoundedInterest = BigDecimal.ZERO;
        final CompoundInterestValues compoundInterestValues = new CompoundInterestValues(compoundedInterest, unCompoundedInterest);

        final List<LocalDate> accrualTransactionDates = savingsAccount.retrieveOrderedAccrualTransactions().stream()
                .map(transaction -> transaction.getTransactionDate()).toList();
        final List<LocalDate> reversedAccrualTransactionDates = savingsAccount.retrieveOrderedAccrualTransactions().stream()
                .filter(transaction -> transaction.isReversed()).map(transaction -> transaction.getTransactionDate()).toList();

        LocalDate accruedTillDate = fromDate;
        LocalDate skippedFromDate = null;
        LocalDate skippedTillDate = null;

        for (PostingPeriod period : allPostingPeriods) {
            LocalDate valueDate = period.getPeriodInterval().endDate();
            List<LocalDate> matchingAccrualDates = accrualTransactionDates.stream().filter(accrualDate -> accrualDate.equals(valueDate))
                    .toList();
            List<LocalDate> matchingAccrualReverseDates = reversedAccrualTransactionDates.stream()
                    .filter(accrualDate -> accrualDate.equals(valueDate)).toList();
            period.calculateInterest(compoundInterestValues);
            if (closedThroughDate != null && !valueDate.isAfter(closedThroughDate)) {
                if (skippedFromDate == null) {
                    skippedFromDate = valueDate;
                }
                skippedTillDate = valueDate;
                continue;
            }
            final LocalDate endDate = period.getPeriodInterval().endDate();
            if (!accrualTransactionDates.contains(period.getPeriodInterval().endDate())
                    || (!matchingAccrualReverseDates.isEmpty() && matchingAccrualDates.size() == matchingAccrualReverseDates.size())) {
                String refNo = (refNoProvider != null) ? refNoProvider.apply(endDate) : null;
                SavingsAccountTransaction savingsAccountTransaction = SavingsAccountTransaction.accrual(savingsAccount,
                        savingsAccount.office(), period.getPeriodInterval().endDate(), period.getInterestEarned().abs(), false, refNo);
                savingsAccountTransaction.setRunningBalance(period.getClosingBalance());
                savingsAccountTransaction.setOverdraftAmount(period.getInterestEarned());
                if (!MathUtil.isZero(savingsAccountTransaction.getAmount())) {
                    savingsAccount.addTransaction(savingsAccountTransaction);
                }
            }
        }

        if (skippedFromDate != null) {
            log.warn("Skipping accruals for savings account {} from {} to {}: GL closed through {}", savingsAccount.getAccountNumber(),
                    skippedFromDate, skippedTillDate, closedThroughDate);
        }
        savingsAccount.setAccruedTillDate(accruedTillDate);
        savingsAccountRepository.saveAndFlush(savingsAccount);
        savingsAccountDomainService.postJournalEntries(savingsAccount, existingTransactionIds, existingReversedTransactionIds, false);
    }

}
