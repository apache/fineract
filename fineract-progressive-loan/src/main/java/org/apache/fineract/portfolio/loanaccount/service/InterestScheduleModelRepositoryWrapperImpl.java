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
package org.apache.fineract.portfolio.loanaccount.service;

import jakarta.persistence.FlushModeType;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.persistence.FlushModeHandler;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.ChangedTransactionDetail;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.ProgressiveLoanModel;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.MoneyHolder;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.ProgressiveTransactionCtx;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanConfigurationDetailsMapper;
import org.apache.fineract.portfolio.loanaccount.repository.ProgressiveLoanModelRepository;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InterestScheduleModelRepositoryWrapperImpl implements InterestScheduleModelRepositoryWrapper {

    private final ProgressiveLoanModelRepository loanModelRepository;
    private final ProgressiveLoanInterestScheduleModelParserService progressiveLoanInterestScheduleModelParserService;
    private final AdvancedPaymentScheduleTransactionProcessor advancedPaymentScheduleTransactionProcessor;
    private final FlushModeHandler flushModeHandler;
    private final LoanMeetingCalendarService loanMeetingCalendarService;

    @Transactional
    @Override
    public ProgressiveLoanInterestScheduleModel writeInterestScheduleModel(Loan loan, ProgressiveLoanInterestScheduleModel model) {
        return writeInterestScheduleModel(loan, model, ThreadLocalContextUtil.getBusinessDate());
    }

    @Transactional
    @Override
    public ProgressiveLoanInterestScheduleModel writeInterestScheduleModel(Loan loan, ProgressiveLoanInterestScheduleModel model,
            LocalDate calculatedTillDate) {
        if (model == null) {
            return null;
        }
        String jsonModel = progressiveLoanInterestScheduleModelParserService.toJson(model);
        flushModeHandler.withFlushMode(FlushModeType.COMMIT, () -> {
            ProgressiveLoanModel progressiveLoanModel = loanModelRepository.findOneByLoanId(loan.getId()).orElseGet(() -> {
                ProgressiveLoanModel plm = new ProgressiveLoanModel();
                plm.setLoan(loan);
                plm.setJsonModelVersion(ProgressiveLoanInterestScheduleModel.getModelVersion());
                return plm;
            });
            progressiveLoanModel.setBusinessDate(calculatedTillDate);
            progressiveLoanModel.setLastModifiedDate(DateUtils.getAuditOffsetDateTime());
            progressiveLoanModel.setJsonModel(jsonModel);
            progressiveLoanModel.setJsonModelVersion(ProgressiveLoanInterestScheduleModel.getModelVersion());
            loanModelRepository.save(progressiveLoanModel);
        });
        return model;
    }

    @Override
    public Optional<ProgressiveLoanModel> findOneByLoanId(Long loanId) {
        AtomicReference<Optional<ProgressiveLoanModel>> progressiveLoanModel = new AtomicReference<>();
        flushModeHandler.withFlushMode(FlushModeType.COMMIT, () -> {
            progressiveLoanModel.set(loanModelRepository.findOneByLoanId(loanId));
        });
        return progressiveLoanModel.get();
    }

    @Override
    public Optional<ProgressiveLoanModel> findOneByLoan(Loan loan) {
        AtomicReference<Optional<ProgressiveLoanModel>> progressiveLoanModelRef = new AtomicReference<>();
        flushModeHandler.withFlushMode(FlushModeType.COMMIT, () -> {
            progressiveLoanModelRef.set(loanModelRepository.findOneByLoan(loan));
        });
        return progressiveLoanModelRef.get();
    }

    @Override
    public Optional<ProgressiveLoanInterestScheduleModel> extractModel(Optional<ProgressiveLoanModel> progressiveLoanModel) {
        return progressiveLoanModel.map(ProgressiveLoanModel::getJsonModel) //
                .map(jsonModel -> progressiveLoanInterestScheduleModelParserService.fromJson(jsonModel,
                        LoanConfigurationDetailsMapper.map(progressiveLoanModel.get().getLoan(), loanMeetingCalendarService),
                        MoneyHelper.getMathContext(),
                        progressiveLoanModel.get().getLoan().getLoanProductRelatedDetail().getInstallmentAmountInMultiplesOf()));
    }

    @Override
    public boolean hasValidModelForDate(Long loanId, LocalDate targetDate) {
        Optional<ProgressiveLoanModel> progressiveLoanModel = findOneByLoanId(loanId);
        LocalDate modelUpdatedTilDate = progressiveLoanModel.map(ProgressiveLoanModel::getBusinessDate).orElse(null);
        return progressiveLoanModel.isPresent() && !targetDate.isBefore(modelUpdatedTilDate);
    }

    @Override
    public Optional<ProgressiveLoanInterestScheduleModel> getSavedModel(Loan loan, LocalDate businessDate) {
        return savedModelForDate(loan, businessDate, true);
    }

    @Override
    public Optional<ProgressiveLoanInterestScheduleModel> readSavedModel(Loan loan, LocalDate businessDate) {
        return savedModelForDate(loan, businessDate, false);
    }

    private Optional<ProgressiveLoanInterestScheduleModel> savedModelForDate(Loan loan, LocalDate businessDate,
            boolean updateInstallments) {
        Optional<ProgressiveLoanModel> progressiveLoanModel = findOneByLoanId(loan.getId());
        Optional<ProgressiveLoanInterestScheduleModel> savedModel = extractModel(progressiveLoanModel);
        if (savedModel.isPresent()) {
            ProgressiveTransactionCtx ctx = new ProgressiveTransactionCtx(loan.getCurrency(), loan.getRepaymentScheduleInstallments(),
                    Set.of(), new MoneyHolder(loan.getTotalOverpaidAsMoney()), new ChangedTransactionDetail(), savedModel.get(),
                    loan.getActiveLoanTermVariations());
            ctx.setChargedOff(loan.isChargedOff());
            ctx.setWrittenOff(loan.isClosedWrittenOff());
            ctx.setContractTerminated(loan.isTerminatedEarly());
            if (progressiveLoanModel.get().getBusinessDate().isBefore(businessDate)) {
                advancedPaymentScheduleTransactionProcessor.recalculateInterestForDate(businessDate, ctx, updateInstallments);
            }
            if (updateInstallments) {
                advancedPaymentScheduleTransactionProcessor.updateOverdueInstallmentsAtMaturity(businessDate, ctx);
            }
        }
        return savedModel;
    }

    @Override
    public Optional<ProgressiveLoanInterestScheduleModel> readProgressiveLoanInterestScheduleModel(final Long loanId,
            final ILoanConfigurationDetails detail, final Integer installmentAmountInMultipliesOf) {
        return loanModelRepository.findOneByLoanId(loanId) //
                .map(ProgressiveLoanModel::getJsonModel) //
                .map(jsonModel -> progressiveLoanInterestScheduleModelParserService.fromJson(jsonModel, detail,
                        MoneyHelper.getMathContext(), installmentAmountInMultipliesOf)); //
    }

    @Override
    public Long removeByLoanId(Long loanId) {
        return loanModelRepository.removeByLoanId(loanId);
    }
}
