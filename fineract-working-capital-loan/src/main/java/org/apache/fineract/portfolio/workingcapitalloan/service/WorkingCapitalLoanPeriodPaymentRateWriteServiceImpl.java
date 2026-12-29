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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanPeriodPaymentRateChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.RateChangeSolve;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanNote;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateChange;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodPaymentRateHistoryHelper;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNoteRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanPeriodPaymentRateChangeRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanDataValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanPeriodPaymentRateWriteServiceImpl implements WorkingCapitalLoanPeriodPaymentRateWriteService {

    private final WorkingCapitalLoanRepository loanRepository;
    private final WorkingCapitalLoanDataValidator validator;
    private final FromJsonHelper fromApiJsonHelper;
    private final WorkingCapitalLoanPeriodPaymentRateChangeRepository rateChangeRepository;
    private final WorkingCapitalLoanAmortizationScheduleWriteService amortizationScheduleWriteService;
    private final WorkingCapitalLoanNoteRepository noteRepository;
    private final BusinessEventNotifierService businessEventNotifierService;

    @Override
    @Transactional
    public CommandProcessingResult updatePeriodPaymentRate(final Long loanId, final JsonCommand command) {
        final WorkingCapitalLoan loan = this.loanRepository.findById(loanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(loanId));
        this.validator.validateUpdatePeriodPaymentRate(command.json(), loan);

        final BigDecimal newRate = this.fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.periodPaymentRateParamName, command.parsedJson());

        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        // Mandatory, so the validator has already rejected a request without it.
        final LocalDate effectiveDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanConstants.effectiveDateParamName);

        // The loan's own rate is the one it was created with and stays that way - a rate change is recorded in the
        // history, never written back onto the loan - so it is the right fallback for a loan whose changes have all
        // been reversed.
        final BigDecimal loanOriginalRate = loan.getLoanProductRelatedDetails().getPeriodPaymentRate();
        final List<WorkingCapitalLoanPeriodPaymentRateChange> rateChanges = this.rateChangeRepository
                .findByWorkingCapitalLoanIdAndReversedFalse(loanId);

        // Only same-date changes are overwritten. Changes on other dates stay active
        // and keep their own segment of the schedule. The reversal is stamped with the business date because it records
        // when the correction was made, not what the reversed change was effective for.
        final List<WorkingCapitalLoanPeriodPaymentRateChange> supersededChanges = rateChanges.stream()
                .filter(change -> !change.isReversed() && change.getEffectiveDate().equals(effectiveDate)).toList();
        for (final WorkingCapitalLoanPeriodPaymentRateChange superseded : supersededChanges) {
            superseded.reverse(businessDate);
        }
        if (!supersededChanges.isEmpty()) {
            this.rateChangeRepository.saveAll(supersededChanges);
        }

        // Resolved after the reversal above, so the predecessor of a same-date overwrite is the rate that was in force
        // before the mistaken change, not the mistaken change itself.
        final BigDecimal previousRate = WorkingCapitalLoanPeriodPaymentRateHistoryHelper.rateInEffectAt(rateChanges, loanOriginalRate,
                effectiveDate);

        final WorkingCapitalLoanPeriodPaymentRateChange rateChange = WorkingCapitalLoanPeriodPaymentRateChange.create(loan, effectiveDate,
                previousRate, newRate);
        this.rateChangeRepository.save(rateChange);

        final List<WorkingCapitalLoanPeriodPaymentRateChange> changesIncludingNew = Stream
                .concat(rateChanges.stream(), Stream.of(rateChange)).toList();

        // A backdated change slots in behind changes that were booked earlier, so the predecessor those recorded at the
        // time is no longer the one in force before them. Restating the chain keeps the history reading the same way
        // regardless of the order the changes were entered.
        final List<WorkingCapitalLoanPeriodPaymentRateChange> restated = WorkingCapitalLoanPeriodPaymentRateHistoryHelper
                .restatePreviousRates(changesIncludingNew, loanOriginalRate);
        if (!restated.isEmpty()) {
            this.rateChangeRepository.saveAll(restated);
        }

        // The rate on the loan's product-related details is deliberately left alone. It records the rate the loan was
        // created with - the base every schedule rebuild starts from - and is a loan-product-level value, not a
        // running "current rate". What is in force on any given date is derived from the history above.
        final ProjectedAmortizationScheduleModel model = this.amortizationScheduleWriteService
                .regenerateAmortizationScheduleOnRateChange(loan);
        recordCalculatedValues(rateChange, model);

        final String noteText = command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.noteParamName);
        createNote(noteText, loan);
        this.loanRepository.saveAndFlush(loan);

        businessEventNotifierService.notifyPostBusinessEvent(new WorkingCapitalLoanPeriodPaymentRateChangedBusinessEvent(loan));

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put(WorkingCapitalLoanConstants.periodPaymentRateParamName, newRate);
        // Read back off the entity rather than reusing the value computed above, so the audit record can never disagree
        // with the row the restate left behind.
        changes.put(WorkingCapitalLoanConstants.previousPeriodPaymentRateParamName, rateChange.getPreviousRate());
        changes.put(WorkingCapitalLoanConstants.effectiveDateParamName, effectiveDate);
        if (StringUtils.isNotBlank(noteText)) {
            changes.put(WorkingCapitalLoanConstants.noteParamName, noteText);
        }

        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(rateChange.getId())
                .withOfficeId(loan.getOfficeId()).withClientId(loan.getClientId()).withLoanId(loanId).with(changes).build();
    }

    void recordCalculatedValues(final WorkingCapitalLoanPeriodPaymentRateChange rateChange,
            final ProjectedAmortizationScheduleModel model) {
        final RateChangeSolve solve = model.rateChangeSolveOn(rateChange.getEffectiveDate());
        if (solve == null) {
            log.warn("Rebuilt schedule solved no rate change on the effective date of rate change {} ({}); calculated values left unset",
                    rateChange.getId(), rateChange.getEffectiveDate());
            return;
        }
        rateChange.applyCalculatedValues(solve.calculatedAnnualEir(), solve.periodPayment().getAmount(), solve.term());
        this.rateChangeRepository.save(rateChange);
    }

    private void createNote(final String noteText, final WorkingCapitalLoan loan) {
        if (StringUtils.isNotBlank(noteText)) {
            final WorkingCapitalLoanNote note = WorkingCapitalLoanNote.create(loan, noteText);
            this.noteRepository.save(note);
        }
    }
}
