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
package org.apache.fineract.portfolio.delinquency.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.configuration.domain.NextPaymentDueDateConfig;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyBucketData;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyRangeData;
import org.apache.fineract.portfolio.delinquency.data.LoanDelinquencyTagHistoryData;
import org.apache.fineract.portfolio.delinquency.data.LoanInstallmentDelinquencyTagData;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketType;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRuleRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyRange;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyRangeRepository;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyAction;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyActionRepository;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyTagHistory;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyTagHistoryRepository;
import org.apache.fineract.portfolio.delinquency.domain.LoanInstallmentDelinquencyTagRepository;
import org.apache.fineract.portfolio.delinquency.exception.DelinquencyBucketNotFoundException;
import org.apache.fineract.portfolio.delinquency.helper.DelinquencyEffectivePauseHelper;
import org.apache.fineract.portfolio.delinquency.helper.InstallmentDelinquencyAggregator;
import org.apache.fineract.portfolio.delinquency.mapper.DelinquencyBucketMapper;
import org.apache.fineract.portfolio.delinquency.mapper.DelinquencyRangeMapper;
import org.apache.fineract.portfolio.delinquency.mapper.LoanDelinquencyTagMapper;
import org.apache.fineract.portfolio.delinquency.validator.LoanDelinquencyActionData;
import org.apache.fineract.portfolio.loanaccount.data.CollectionData;
import org.apache.fineract.portfolio.loanaccount.data.DelinquencyPausePeriod;
import org.apache.fineract.portfolio.loanaccount.data.InstallmentLevelDelinquency;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductGeneralRuleException;
import org.jspecify.annotations.NonNull;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DelinquencyReadPlatformServiceImpl implements DelinquencyReadPlatformService {

    private static final int CURRENT_TAG_BATCH_SIZE = 1000;

    protected final DelinquencyRangeRepository repositoryRange;
    protected final DelinquencyBucketRepository repositoryBucket;
    protected final DelinquencyMinimumPaymentPeriodAndRuleRepository minimumPaymentPeriodAndRuleRepository;
    protected final LoanDelinquencyTagHistoryRepository repositoryLoanDelinquencyTagHistory;
    protected final DelinquencyRangeMapper mapperRange;
    protected final DelinquencyBucketMapper mapperBucket;
    protected final LoanDelinquencyTagMapper mapperLoanDelinquencyTagHistory;
    protected final LoanRepository loanRepository;
    protected final LoanDelinquencyDomainService loanDelinquencyDomainService;
    protected final LoanInstallmentDelinquencyTagRepository repositoryLoanInstallmentDelinquencyTag;
    protected final LoanDelinquencyActionRepository loanDelinquencyActionRepository;
    protected final DelinquencyEffectivePauseHelper delinquencyEffectivePauseHelper;
    protected final ConfigurationDomainService configurationDomainService;
    protected final LoanTransactionRepository loanTransactionRepository;
    protected final PossibleNextRepaymentCalculationServiceDiscovery possibleNextRepaymentCalculationServiceDiscovery;
    protected final LoanBalanceService loanBalanceService;

    @Override
    public List<DelinquencyRangeData> retrieveAllDelinquencyRanges() {
        final List<DelinquencyRange> delinquencyRangeList = repositoryRange.findAll();
        return mapperRange.map(delinquencyRangeList);
    }

    @Override
    public DelinquencyRangeData retrieveDelinquencyRange(Long delinquencyRangeId) {
        DelinquencyRange delinquencyRangeList = repositoryRange.getReferenceById(delinquencyRangeId);
        return mapperRange.map(delinquencyRangeList);
    }

    @Override
    public List<DelinquencyBucketData> retrieveAllDelinquencyBuckets() {
        return mapAndEnrich(repositoryBucket.findAllBuckets());
    }

    @Override
    public List<DelinquencyBucketData> retrieveDelinquencyBucketsByType(final DelinquencyBucketType bucketType) {
        return mapAndEnrich(repositoryBucket.findByBucketType(bucketType));
    }

    private List<DelinquencyBucketData> mapAndEnrich(final List<DelinquencyBucket> delinquencyBuckets) {
        final List<DelinquencyBucketData> result = mapperBucket.map(delinquencyBuckets);
        result.forEach(this::enrichWorkingCapitalConfiguration);
        return result;
    }

    @Override
    public DelinquencyBucketData retrieveDelinquencyBucket(Long delinquencyBucketId) {
        if (!repositoryBucket.existsById(delinquencyBucketId)) {
            throw DelinquencyBucketNotFoundException.notFound(delinquencyBucketId);
        }
        final DelinquencyBucket delinquencyBucket = repositoryBucket.getReferenceById(delinquencyBucketId);
        final DelinquencyBucketData delinquencyBucketData = mapperBucket.map(delinquencyBucket);
        delinquencyBucketData.setRanges(mapperRange.map(delinquencyBucket.getRanges()));
        enrichWorkingCapitalConfiguration(delinquencyBucketData);
        return delinquencyBucketData;
    }

    private void enrichWorkingCapitalConfiguration(DelinquencyBucketData bucketData) {
        if (bucketData != null && DelinquencyBucketType.WORKING_CAPITAL.equals(bucketData.getBucketType()) && bucketData.getId() != null) {
            minimumPaymentPeriodAndRuleRepository.findByBucketId(bucketData.getId())
                    .ifPresent(rule -> bucketData.setMinimumPaymentPeriodAndRule(mapperBucket.map(rule)));
        }
    }

    @Override
    public DelinquencyRangeData retrieveCurrentDelinquencyTag(Long loanId) {
        final Loan loan = this.loanRepository.getReferenceById(loanId);
        Optional<LoanDelinquencyTagHistory> optLoanDelinquencyTag = this.repositoryLoanDelinquencyTagHistory
                .findByLoanAndLiftedOnDateIsNull(loan);
        return optLoanDelinquencyTag.map(loanDelinquencyTagHistory -> mapperRange.map(loanDelinquencyTagHistory.getDelinquencyRange()))
                .orElse(null);
    }

    @Override
    public Map<Long, DelinquencyRangeData> retrieveCurrentDelinquencyTags(final Collection<Long> loanIds) {
        final Map<Long, DelinquencyRangeData> tags = new HashMap<>();
        if (loanIds == null || loanIds.isEmpty()) {
            return tags;
        }
        final List<Long> ids = new ArrayList<>(loanIds);
        for (int from = 0; from < ids.size(); from += CURRENT_TAG_BATCH_SIZE) {
            final List<Long> batch = ids.subList(from, Math.min(from + CURRENT_TAG_BATCH_SIZE, ids.size()));
            for (final Object[] row : this.repositoryLoanDelinquencyTagHistory.findOpenDelinquencyRangesByLoanIds(batch)) {
                tags.putIfAbsent((Long) row[0], mapperRange.map((DelinquencyRange) row[1]));
            }
        }
        return tags;
    }

    @Override
    public Collection<LoanDelinquencyTagHistoryData> retrieveDelinquencyRangeHistory(Long loanId) {
        final Loan loan = this.loanRepository.getReferenceById(loanId);
        final List<LoanDelinquencyTagHistory> loanDelinquencyTagData = this.repositoryLoanDelinquencyTagHistory
                .findByLoanOrderByAddedOnDateDesc(loan);
        return mapperLoanDelinquencyTagHistory.map(loanDelinquencyTagData);
    }

    @Override
    public CollectionData calculateLoanCollectionData(final Long loanId) {
        final Optional<Loan> optLoan = this.loanRepository.findById(loanId);

        CollectionData collectionData = CollectionData.template();
        if (optLoan.isPresent()) {
            final Loan loan = optLoan.get();

            // If the Loan is not Active yet or is cancelled (rejected or withdrawn), return template data
            if (loan.isSubmittedAndPendingApproval() || loan.isApproved() || loan.isCancelled()) {
                if (loan.getLoanProduct() != null && loan.getLoanProduct().isAllowApprovedDisbursedAmountsOverApplied()) {
                    collectionData.setAvailableDisbursementAmountWithOverApplied(calculateAvailableDisbursementAmountWithOverApplied(loan));
                }
                return collectionData;
            }

            final List<LoanDelinquencyAction> savedDelinquencyList = retrieveLoanDelinquencyActions(loanId);
            List<LoanDelinquencyActionData> effectiveDelinquencyList = delinquencyEffectivePauseHelper
                    .calculateEffectiveDelinquencyList(savedDelinquencyList);

            final NextPaymentDueDateConfig nextPaymentDueDateConfig = configurationDomainService.getNextPaymentDateConfigForLoan();

            // Below method calculates delinquency for active loans only and returns template data for Closed or
            // Overpaid
            // loans
            collectionData = loanDelinquencyDomainService.getOverdueCollectionData(loan, effectiveDelinquencyList);
            collectionData.setAvailableDisbursementAmount(calculateAvailableDisbursementAmount(loan));
            collectionData.setAvailableDisbursementAmountWithOverApplied(calculateAvailableDisbursementAmountWithOverApplied(loan));
            collectionData.setNextPaymentDueDate(possibleNextRepaymentDate(nextPaymentDueDateConfig, loan));
            PossibleNextRepaymentCalculationService possibleNextRepaymentCalculationService = possibleNextRepaymentCalculationServiceDiscovery
                    .getService(loan);
            if (possibleNextRepaymentCalculationService != null) {
                collectionData.setNextPaymentAmount(
                        possibleNextRepaymentCalculationService.possibleNextRepaymentAmount(loan, collectionData.getNextPaymentDueDate(),
                                MathUtil.isGreaterThanZero(loanBalanceService.getDisbursedAmount(loan))));
            }

            final LoanTransaction lastPayment = loan.getLastPaymentTransaction();
            if (lastPayment != null) {
                collectionData.setLastPaymentDate(lastPayment.getTransactionDate());
                collectionData.setLastPaymentAmount(lastPayment.getAmount());
            }

            final LoanTransaction lastRepaymentTransaction = loan.getLastRepaymentOrDownPaymentTransaction();
            if (lastRepaymentTransaction != null) {
                collectionData.setLastRepaymentDate(lastRepaymentTransaction.getTransactionDate());
                collectionData.setLastRepaymentAmount(lastRepaymentTransaction.getAmount());
            }

            enrichWithDelinquencyPausePeriodInfo(collectionData, effectiveDelinquencyList, ThreadLocalContextUtil.getBusinessDate());

            if (optLoan.get().isEnableInstallmentLevelDelinquency()) {
                addInstallmentLevelDelinquencyData(collectionData, loanId);
            }
        }

        return collectionData;
    }

    @Override
    public BigDecimal calculateAvailableDisbursementAmountWithOverApplied(@NonNull final Loan loan) {
        final LoanProduct loanProduct = loan.getLoanProduct();

        // Start with approved principal
        BigDecimal approvedWithOverApplied = loan.getApprovedPrincipal();

        // If over applied amount is enabled, calculate the maximum allowed amount
        if (loanProduct != null && loanProduct.isAllowApprovedDisbursedAmountsOverApplied()) {
            if (loanProduct.getOverAppliedCalculationType() != null) {
                if ("percentage".equalsIgnoreCase(loanProduct.getOverAppliedCalculationType())) {
                    final BigDecimal overAppliedNumber = BigDecimal.valueOf(loanProduct.getOverAppliedNumber());
                    final BigDecimal totalPercentage = BigDecimal.valueOf(1)
                            .add(overAppliedNumber.divide(BigDecimal.valueOf(100), MoneyHelper.getMathContext()));
                    approvedWithOverApplied = loan.getProposedPrincipal().multiply(totalPercentage);
                } else {
                    approvedWithOverApplied = loan.getProposedPrincipal().add(BigDecimal.valueOf(loanProduct.getOverAppliedNumber()));
                }
            } else {
                throw new LoanProductGeneralRuleException("overAppliedCalculationType.must.be.percentage.or.flat",
                        "Over Applied Calculation Type Must Be 'percentage' or 'flat'");
            }
        }

        // Calculate available amount: (approved + over applied) - expected tranches - disbursed - capitalized income
        if (loan.isMultiDisburmentLoan() && loan.getDisbursementDetails() != null) {
            final BigDecimal expectedDisbursementAmount = loan.getDisbursementDetails().stream()
                    .filter(detail -> detail.actualDisbursementDate() == null).map(LoanDisbursementDetails::getPrincipal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            approvedWithOverApplied = approvedWithOverApplied.subtract(expectedDisbursementAmount);
        }

        BigDecimal availableDisbursementAmount = approvedWithOverApplied.subtract(loanBalanceService.getDisbursedAmount(loan));

        if (loan.getLoanRepaymentScheduleDetail().isEnableIncomeCapitalization()) {
            final LoanSummary loanSummary = loan.getSummary();
            if (loanSummary != null) {
                final BigDecimal totalCapitalizedIncome = MathUtil.nullToZero(loanSummary.getTotalCapitalizedIncome());
                final BigDecimal totalCapitalizedIncomeAdjustment = MathUtil.nullToZero(loanSummary.getTotalCapitalizedIncomeAdjustment());
                final BigDecimal netCapitalizedIncome = totalCapitalizedIncome.subtract(totalCapitalizedIncomeAdjustment);
                availableDisbursementAmount = availableDisbursementAmount.subtract(netCapitalizedIncome);
            }
        }

        // Ensure availableDisbursementAmount is never negative
        return availableDisbursementAmount.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : availableDisbursementAmount;
    }

    private BigDecimal calculateAvailableDisbursementAmount(@NonNull final Loan loan) {
        BigDecimal availableDisbursementAmount = loan.getApprovedPrincipal().subtract(loanBalanceService.getDisbursedAmount(loan));
        if (loan.getLoanRepaymentScheduleDetail().isEnableIncomeCapitalization()) {
            final LoanSummary loanSummary = loan.getSummary();
            if (loanSummary != null) {
                final BigDecimal totalCapitalizedIncome = MathUtil.nullToZero(loanSummary.getTotalCapitalizedIncome());
                final BigDecimal totalCapitalizedIncomeAdjustment = MathUtil.nullToZero(loanSummary.getTotalCapitalizedIncomeAdjustment());
                final BigDecimal netCapitalizedIncome = totalCapitalizedIncome.subtract(totalCapitalizedIncomeAdjustment);
                availableDisbursementAmount = availableDisbursementAmount.subtract(netCapitalizedIncome);
            }
        }

        // Ensure availableDisbursementAmount is never negative
        return availableDisbursementAmount.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : availableDisbursementAmount;
    }

    private void addInstallmentLevelDelinquencyData(CollectionData collectionData, Long loanId) {
        Collection<LoanInstallmentDelinquencyTagData> loanInstallmentDelinquencyTagData = retrieveLoanInstallmentsCurrentDelinquencyTag(
                loanId);
        if (loanInstallmentDelinquencyTagData != null && !loanInstallmentDelinquencyTagData.isEmpty()) {
            List<InstallmentLevelDelinquency> aggregated = InstallmentDelinquencyAggregator
                    .aggregateAndSort(loanInstallmentDelinquencyTagData);
            collectionData.setInstallmentLevelDelinquency(aggregated);
        }
    }

    void enrichWithDelinquencyPausePeriodInfo(CollectionData collectionData, Collection<LoanDelinquencyActionData> effectiveDelinquencyList,
            LocalDate businessDate) {
        List<DelinquencyPausePeriod> result = effectiveDelinquencyList.stream() //
                .sorted(Comparator.comparing(LoanDelinquencyActionData::getStartDate)) //
                .map(lda -> toDelinquencyPausePeriod(businessDate, lda)).toList(); //
        collectionData.setDelinquencyPausePeriods(result);
    }

    @NonNull
    private static DelinquencyPausePeriod toDelinquencyPausePeriod(LocalDate businessDate, LoanDelinquencyActionData lda) {
        return new DelinquencyPausePeriod(!lda.getStartDate().isAfter(businessDate) && !businessDate.isAfter(lda.getEndDate()),
                lda.getStartDate(), lda.getEndDate());
    }

    @Override
    public Collection<LoanInstallmentDelinquencyTagData> retrieveLoanInstallmentsCurrentDelinquencyTag(Long loanId) {
        return repositoryLoanInstallmentDelinquencyTag.findInstallmentDelinquencyTags(loanId);
    }

    @Override
    public List<LoanDelinquencyAction> retrieveLoanDelinquencyActions(Long loanId) {
        final Optional<Loan> optLoan = this.loanRepository.findById(loanId);
        if (optLoan.isPresent()) {
            return loanDelinquencyActionRepository.findByLoanOrderById(optLoan.get());
        }
        return List.of();
    }

    private LocalDate possibleNextRepaymentDate(final NextPaymentDueDateConfig nextPaymentDueDateConfig, final Loan loan) {
        return switch (nextPaymentDueDateConfig) {
            case EARLIEST_UNPAID_DATE -> getEarliestUnpaidInstallmentDate(loan);
            case NEXT_UNPAID_DUE_DATE -> getNextUnpaidInstallmentDueDate(loan);
        };
    }

    private LocalDate getEarliestUnpaidInstallmentDate(final Loan loan) {
        LocalDate earliestUnpaidInstallmentDate = DateUtils.getBusinessLocalDate();
        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        for (final LoanRepaymentScheduleInstallment installment : installments) {
            if (installment.isNotFullyPaidOff()) {
                earliestUnpaidInstallmentDate = installment.getDueDate();
                break;
            }
        }

        final LocalDate lastTransactionDate = loanTransactionRepository.findLastRepaymentLikeTransactionDate(loan).orElse(null);

        LocalDate possibleNextRepaymentDate = earliestUnpaidInstallmentDate;
        if (DateUtils.isAfter(lastTransactionDate, earliestUnpaidInstallmentDate)) {
            possibleNextRepaymentDate = lastTransactionDate;
        }

        return possibleNextRepaymentDate;
    }

    private LocalDate getNextUnpaidInstallmentDueDate(final Loan loan) {
        List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments();
        LocalDate currentBusinessDate = DateUtils.getBusinessLocalDate();
        LocalDate expectedMaturityDate = loan.determineExpectedMaturityDate();
        LocalDate nextUnpaidInstallmentDate = expectedMaturityDate;

        for (final LoanRepaymentScheduleInstallment installment : installments) {
            boolean isCurrentDateBeforeInstallmentAndLoanPeriod = DateUtils.isBefore(currentBusinessDate, installment.getDueDate())
                    && DateUtils.isBefore(currentBusinessDate, expectedMaturityDate);
            if (installment.isDownPayment()) {
                isCurrentDateBeforeInstallmentAndLoanPeriod = DateUtils.isEqual(currentBusinessDate, installment.getDueDate())
                        && DateUtils.isBefore(currentBusinessDate, expectedMaturityDate);
            }
            if (isCurrentDateBeforeInstallmentAndLoanPeriod && installment.isNotFullyPaidOff()) {
                nextUnpaidInstallmentDate = installment.getDueDate();
                break;
            }
        }
        return nextUnpaidInstallmentDate;
    }

}
