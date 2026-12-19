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
package org.apache.fineract.infrastructure.configuration.service;

import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.apache.fineract.query.QMShareAccount.mShareAccount;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQueryFactory;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.AllArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationDataValidator;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationAllowedValues;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationProperty;
import org.apache.fineract.infrastructure.configuration.exception.GlobalConfigurationPropertyCannotBeModfied;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.security.exception.ForcePasswordResetException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@AllArgsConstructor
public class GlobalConfigurationPropertyUpdateService {

    private final SQLQueryFactory queryFactory;
    private final GlobalConfigurationDataValidator globalConfigurationDataValidator;

    @Transactional
    public Map<String, Object> update(final GlobalConfigurationProperty property, final JsonCommand command) {
        final Map<String, Object> actualChanges = new LinkedHashMap<>(7);

        if (property.isTrapDoor() && isAnyProductAlreadyCreated()) {
            throw new GlobalConfigurationPropertyCannotBeModfied(property.getId());
        }

        // after the trap door check, so a locked configuration is reported as such rather than as a bad value
        globalConfigurationDataValidator.validateAllowedValues(command, property.getName());

        final String enabledParamName = "enabled";
        if (command.isChangeInBooleanParameterNamed(enabledParamName, property.isEnabled())) {
            final boolean newValue = command.booleanPrimitiveValueOfParameterNamed(enabledParamName);
            actualChanges.put(enabledParamName, newValue);
            property.setEnabled(newValue);
        }

        final String valueParamName = "value";
        final Long previousValue = property.getValue();
        if (command.isChangeInLongParameterNamed(valueParamName, property.getValue())) {
            final Long newValue = command.longValueOfParameterNamed(valueParamName);
            actualChanges.put(valueParamName, newValue);
            property.setValue(newValue);
        }

        final String dateValueParamName = "dateValue";
        if (command.isChangeInDateParameterNamed(dateValueParamName, property.getDateValue())) {
            final LocalDate newDateValue = command.localDateValueOfParameterNamed(dateValueParamName);
            actualChanges.put(dateValueParamName, newDateValue);
            property.setDateValue(newDateValue);
        }

        final String stringValueParamName = "stringValue";
        if (command.parameterExists(stringValueParamName)) {
            final String requestedStringValue = command.stringValueOfParameterNamed(stringValueParamName);
            final String newStringValue = GlobalConfigurationAllowedValues.find(property.getName())
                    .map(allowedValues -> allowedValues.canonicalize(requestedStringValue)).orElse(requestedStringValue);
            if (!Objects.equals(property.getStringValue(), newStringValue)) {
                actualChanges.put(stringValueParamName, newStringValue);
                property.setStringValue(newStringValue);
            }
        }

        final String passwordPropertyName = GlobalConfigurationConstants.FORCE_PASSWORD_RESET_DAYS;
        if (property.getName().equalsIgnoreCase(passwordPropertyName)) {
            if ((property.isEnabled() && command.hasParameter(valueParamName) && (property.getValue() == 0))
                    || (property.isEnabled() && !command.hasParameter(valueParamName) && (previousValue == 0))) {
                throw new ForcePasswordResetException();
            }
        }

        return actualChanges;
    }

    private boolean isAnyProductAlreadyCreated() {
        final BooleanExpression productsExist = SQLExpressions.selectOne().from(mLoan).exists()
                .or(SQLExpressions.selectOne().from(mSavingsAccount).exists()).or(SQLExpressions.selectOne().from(mShareAccount).exists());
        return BooleanUtils.isTrue(queryFactory.select(productsExist.as("products_exist")).fetchOne());
    }
}
