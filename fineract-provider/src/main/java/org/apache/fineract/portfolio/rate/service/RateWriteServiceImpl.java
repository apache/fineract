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
package org.apache.fineract.portfolio.rate.service;

import static org.apache.fineract.portfolio.rate.api.RateApiConstants.approveUserIdParamName;

import jakarta.persistence.PersistenceException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.rate.domain.Rate;
import org.apache.fineract.portfolio.rate.domain.RateAppliesTo;
import org.apache.fineract.portfolio.rate.domain.RateRepository;
import org.apache.fineract.portfolio.rate.exception.RateNotFoundException;
import org.apache.fineract.portfolio.rate.serialization.RateDefinitionCommandFromApiJsonDeserializer;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.exception.UserNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bowpi GT Created by Jose on 19/07/2017.
 */
@RequiredArgsConstructor
@Slf4j
public class RateWriteServiceImpl implements RateWriteService {

    private final RateRepository rateRepository;
    private final AppUserRepository appUserRepository;
    private final PlatformSecurityContext context;
    private final RateDefinitionCommandFromApiJsonDeserializer fromApiJsonDeserializer;

    @Override
    public CommandProcessingResult createRate(JsonCommand command) {
        try {
            this.context.authenticatedUser();
            this.fromApiJsonDeserializer.validateForCreate(command.json());

            final Long approveUserId = command.longValueOfParameterNamed(approveUserIdParamName);
            AppUser approveUser = null;
            if (approveUserId != null) {
                approveUser = this.appUserRepository.findById(approveUserId).orElseThrow(() -> new UserNotFoundException(approveUserId));
            }
            final String name = command.stringValueOfParameterNamed("name");
            final BigDecimal percentage = command.bigDecimalValueOfParameterNamed("percentage");
            final RateAppliesTo productApply = RateAppliesTo.fromInt(command.integerValueOfParameterNamed("productApply"));
            final boolean active = command.booleanPrimitiveValueOfParameterNamed("active");
            final Rate rate = Rate.createNew(name, percentage, productApply, active, approveUser);

            this.rateRepository.saveAndFlush(rate);

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(rate.getId()) //
                    .build();

        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleRateDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleRateDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    @Transactional
    @Override
    public CommandProcessingResult updateRate(final Long rateId, final JsonCommand command) {
        try {
            this.context.authenticatedUser();

            final Rate rateToUpdate = this.rateRepository.findById(rateId).orElseThrow(() -> new RateNotFoundException(rateId));

            final Map<String, Object> changes = applyChanges(rateToUpdate, command);

            this.fromApiJsonDeserializer.validateForUpdate(command.json());

            if (changes.containsKey(approveUserIdParamName)) {
                final Long newApproveUserId = (Long) changes.get(approveUserIdParamName);
                AppUser newApproveUser = null;
                if (newApproveUserId != null) {
                    newApproveUser = this.appUserRepository.findById(newApproveUserId)
                            .orElseThrow(() -> new UserNotFoundException(newApproveUserId));
                }
                rateToUpdate.setApproveUser(newApproveUser);
            }
            if (!changes.isEmpty()) {
                this.rateRepository.saveAndFlush(rateToUpdate);
            }

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(rateId) //
                    .with(changes) //
                    .build();

        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleRateDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.resourceResult(-1L);
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleRateDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    private Map<String, Object> applyChanges(final Rate rate, final JsonCommand command) {
        final Map<String, Object> actualChanges = new LinkedHashMap<>(7);

        final String nameParamName = "name";
        if (command.isChangeInStringParameterNamed(nameParamName, rate.getName())) {
            final String newValue = command.stringValueOfParameterNamed(nameParamName);
            actualChanges.put(nameParamName, newValue);
            rate.updateName(newValue);
        }

        final String percentageParamName = "percentage";
        if (command.isChangeInBigDecimalParameterNamed(percentageParamName, rate.getPercentage())) {
            final BigDecimal newValue = command.bigDecimalValueOfParameterNamed(percentageParamName);
            actualChanges.put(percentageParamName, newValue);
            rate.updatePercentage(newValue);
        }

        final String productApplyParamName = "productApply";
        if (command.isChangeInIntegerParameterNamed(productApplyParamName, rate.getProductApply())) {
            rate.updateProductApply(command.integerValueOfParameterNamed(productApplyParamName));
        }

        final String activeParamName = "active";
        if (command.isChangeInBooleanParameterNamed(activeParamName, rate.isActive())) {
            final boolean newValue = command.booleanPrimitiveValueOfParameterNamed(activeParamName);
            actualChanges.put(activeParamName, newValue);
            rate.updateActive(newValue);
        }

        if (command.isChangeInLongParameterNamed(approveUserIdParamName, rate.getApproveUserId())) {
            final Long newValue = command.longValueOfParameterNamed(approveUserIdParamName);
            actualChanges.put(approveUserIdParamName, newValue);
        }

        return actualChanges;
    }

    /*
     * Guaranteed to throw an exception no matter what the data integrity issue is.
     */
    private void handleRateDataIntegrityIssues(final JsonCommand command, final Throwable realCause, final Exception dve) {
        if (realCause.getMessage().contains("rate_name_org")) {
            final String name = command.stringValueOfParameterNamed("name");
            throw new PlatformDataIntegrityException("error.msg.fund.duplicate.externalId",
                    "A rate with name '" + name + "' already exists", "name", name);
        }

        log.error("Error due to Exception", dve);
        throw ErrorHandler.getMappable(dve, "error.msg.fund.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource: " + realCause.getMessage());
    }
}
