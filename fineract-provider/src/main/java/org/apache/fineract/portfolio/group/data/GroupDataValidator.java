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
package org.apache.fineract.portfolio.group.data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.group.api.GroupingTypesApiConstants;
import org.springframework.stereotype.Component;

@Component
public class GroupDataValidator {

    public void validateActivationDates(LocalDate activationDate, LocalDate submittedOnDate, Office office) {

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        validateDates(activationDate, submittedOnDate, office, dataValidationErrors);
        throwExceptionIfErrors(dataValidationErrors);
    }

    private void validateDates(LocalDate activationDate, LocalDate submittedOnDate, Office office,
            List<ApiParameterError> dataValidationErrors) {
        if (submittedOnDate != null && DateUtils.isDateInTheFuture(submittedOnDate)) {
            final String defaultUserMessage = "Submitted on date cannot be in the future.";
            final String globalisationMessageCode = "error.msg.group.submittedOnDate.in.the.future";
            final ApiParameterError error = ApiParameterError.parameterError(globalisationMessageCode, defaultUserMessage,
                    GroupingTypesApiConstants.submittedOnDateParamName, submittedOnDate);

            dataValidationErrors.add(error);
        }
        if (activationDate != null && DateUtils.isAfter(submittedOnDate, activationDate)) {
            final String defaultUserMessage = "Submitted on date cannot be after the activation date";
            final ApiParameterError error = ApiParameterError.parameterError("error.msg.group.submittedOnDate.after.activation.date",
                    defaultUserMessage, GroupingTypesApiConstants.submittedOnDateParamName, submittedOnDate);

            dataValidationErrors.add(error);
        }
        if (activationDate != null && DateUtils.isDateInTheFuture(activationDate)) {
            final String defaultUserMessage = "Activation date cannot be in the future.";
            final ApiParameterError error = ApiParameterError.parameterError("error.msg.group.activationDate.in.the.future",
                    defaultUserMessage, GroupingTypesApiConstants.activationDateParamName, activationDate);

            dataValidationErrors.add(error);
        }
        if (activationDate != null) {
            if (office.isOpeningDateAfter(activationDate)) {
                final String defaultUserMessage = "Activation date cannot be a date before the office opening date.";
                final ApiParameterError error = ApiParameterError.parameterError(
                        "error.msg.group.activationDate.cannot.be.before.office.activation.date", defaultUserMessage,
                        GroupingTypesApiConstants.activationDateParamName, activationDate);
                dataValidationErrors.add(error);
            }
        }

    }

    private void throwExceptionIfErrors(final List<ApiParameterError> dataValidationErrors) {
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }

}
