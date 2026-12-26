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

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachDisableBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachEnableBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachPauseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachRescheduleBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachResetBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachResumeBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.workingcapitalloan.loan.WorkingCapitalLoanBreachUndoResetBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachAction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachActionType;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.validator.WorkingCapitalLoanBreachActionParseAndValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanBreachActionWriteServiceImpl implements WorkingCapitalLoanBreachActionWriteService {

    private final WorkingCapitalLoanRepository loanRepository;
    private final WorkingCapitalLoanBreachActionRepository actionRepository;
    private final WorkingCapitalLoanBreachActionParseAndValidator validator;
    private final WorkingCapitalLoanBreachScheduleService breachScheduleService;
    private final WorkingCapitalLoanBreachResetService breachResetService;
    private final BusinessEventNotifierService businessEventNotifierService;

    @Transactional
    @Override
    public CommandProcessingResult createBreachAction(final Long workingCapitalLoanId, final JsonCommand command) {
        final WorkingCapitalLoan workingCapitalLoan = loanRepository.findById(workingCapitalLoanId)
                .orElseThrow(() -> new WorkingCapitalLoanNotFoundException(workingCapitalLoanId));

        final List<WorkingCapitalLoanBreachAction> existing = actionRepository.findByWorkingCapitalLoanIdOrderById(workingCapitalLoanId);

        final WorkingCapitalLoanBreachAction breachAction = validator.validateAndParse(command, workingCapitalLoan, existing);

        final WorkingCapitalLoanBreachAction saved = actionRepository.saveAndFlush(breachAction);
        log.debug("Created WC loan breach action {} for loan {}", breachAction.getAction(), workingCapitalLoanId);

        if (WorkingCapitalLoanBreachActionType.PAUSE.equals(breachAction.getAction())
                || WorkingCapitalLoanBreachActionType.RESUME.equals(breachAction.getAction())
                || WorkingCapitalLoanBreachActionType.RESCHEDULE.equals(breachAction.getAction())) {
            breachScheduleService.replayForBreachAction(workingCapitalLoan, saved);
        } else if (WorkingCapitalLoanBreachActionType.RESET.equals(breachAction.getAction())) {
            breachResetService.resetBreach(workingCapitalLoan, saved);
        } else if (WorkingCapitalLoanBreachActionType.UNDO_RESET.equals(breachAction.getAction())) {
            breachResetService.undoResetBreach(workingCapitalLoan, saved, existing);
        } else if (WorkingCapitalLoanBreachActionType.ENABLE.equals(breachAction.getAction())) {
            final Optional<WorkingCapitalLoanBreachAction> closedDisable = existing.stream()
                    .filter(action -> WorkingCapitalLoanBreachActionType.DISABLE == action.getAction()).reduce((first, second) -> second);
            closedDisable.ifPresent(action -> {
                action.setEndDate(breachAction.getStartDate().minusDays(1));
                actionRepository.saveAndFlush(action);
            });
            // Nothing was evaluated or updated while disabled, so every period is recalculated as if the loan had never
            // been disabled.
            if (!breachScheduleService.hasSchedule(workingCapitalLoanId)) {
                breachScheduleService.generateInitialPeriod(workingCapitalLoan);
            }
            breachScheduleService.removePeriodsOfObsoleteChargebacks(workingCapitalLoan);
            closedDisable.ifPresent(
                    action -> breachScheduleService.startPeriodsAtChargebacksAfterMaturity(workingCapitalLoan, action.getStartDate()));
            breachScheduleService.recalculateMinimumPayment(workingCapitalLoan);
            breachScheduleService.reprocessBreachSchedule(workingCapitalLoan);
        }

        businessEventNotifierService.notifyPostBusinessEvent(breachActionEvent(breachAction.getAction(), workingCapitalLoan));

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(saved.getId()) //
                .withLoanId(workingCapitalLoanId) //
                .withOfficeId(workingCapitalLoan.getOfficeId()) //
                .withClientId(workingCapitalLoan.getClientId()) //
                .build();
    }

    private BusinessEvent<?> breachActionEvent(final WorkingCapitalLoanBreachActionType actionType, final WorkingCapitalLoan loan) {
        return switch (actionType) {
            case DISABLE -> new WorkingCapitalLoanBreachDisableBusinessEvent(loan);
            case ENABLE -> new WorkingCapitalLoanBreachEnableBusinessEvent(loan);
            case PAUSE -> new WorkingCapitalLoanBreachPauseBusinessEvent(loan);
            case RESUME -> new WorkingCapitalLoanBreachResumeBusinessEvent(loan);
            case RESCHEDULE -> new WorkingCapitalLoanBreachRescheduleBusinessEvent(loan);
            case RESET -> new WorkingCapitalLoanBreachResetBusinessEvent(loan);
            case UNDO_RESET -> new WorkingCapitalLoanBreachUndoResetBusinessEvent(loan);
        };
    }

}
