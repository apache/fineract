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
package org.apache.fineract.portfolio.loanaccount.guarantor.serialization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanaccount.guarantor.GuarantorConstants.GuarantorJSONinputParams;
import org.apache.fineract.portfolio.loanaccount.guarantor.command.GuarantorCommand;
import org.junit.jupiter.api.Test;

class GuarantorCommandFromApiJsonDeserializerTest {

    private final GuarantorCommandFromApiJsonDeserializer underTest = new GuarantorCommandFromApiJsonDeserializer(new FromJsonHelper());

    @Test
    void extractsAllTypedExternalAndInternalParameters() {
        final String json = """
                {
                  "clientRelationshipTypeId": 5,
                  "guarantorTypeId": 3,
                  "firstname": "Jane",
                  "lastname": "Doe",
                  "addressLine1": "123 Main",
                  "addressLine2": "Suite 4",
                  "city": "Austin",
                  "state": "TX",
                  "country": "US",
                  "zip": "78701",
                  "housePhoneNumber": "555-0100",
                  "mobileNumber": "555-0199",
                  "comment": "Primary guarantor",
                  "dob": "15 March 1990",
                  "savingsId": 30,
                  "amount": 250.50,
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """;

        final GuarantorCommand command = underTest.commandFromApiJson(json);

        assertTrue(command.isExternalGuarantor());
        assertEquals(5L, command.getClientRelationshipTypeId());
        assertEquals(3, command.getGuarantorTypeId());
        assertEquals("Jane", command.getFirstname());
        assertEquals("Doe", command.getLastname());
        assertEquals("123 Main", command.getAddressLine1());
        assertEquals("Suite 4", command.getAddressLine2());
        assertEquals("Austin", command.getCity());
        assertEquals("TX", command.getState());
        assertEquals("US", command.getCountry());
        assertEquals("78701", command.getZip());
        assertEquals("555-0100", command.getHousePhoneNumber());
        assertEquals("555-0199", command.getMobileNumber());
        assertEquals("Primary guarantor", command.getComment());
        assertEquals(LocalDate.of(1990, 3, 15), command.getDobAsDate());
        assertEquals(30L, command.getSavingsId());
        assertEquals(0, BigDecimal.valueOf(250.50).compareTo(command.getAmount()));
        assertTrue(command.hasParameter(GuarantorJSONinputParams.FIRSTNAME.getValue()));
        assertFalse(command.hasParameter(GuarantorJSONinputParams.ENTITY_ID.getValue()));
    }

    @Test
    void distinguishesOmittedParametersFromExplicitNullAndEmptyString() {
        final String json = """
                {
                  "guarantorTypeId": 3,
                  "city": null,
                  "comment": "",
                  "dob": null,
                  "clientRelationshipTypeId": null
                }
                """;

        final GuarantorCommand command = underTest.commandFromApiJson(json);

        assertTrue(command.hasParameter(GuarantorJSONinputParams.CITY.getValue()));
        assertNull(command.getCity());
        assertTrue(command.hasParameter(GuarantorJSONinputParams.COMMENT.getValue()));
        assertNull(command.getComment());
        assertTrue(command.hasParameter(GuarantorJSONinputParams.DATE_OF_BIRTH.getValue()));
        assertNull(command.getDobAsDate());
        assertTrue(command.hasParameter(GuarantorJSONinputParams.CLIENT_RELATIONSHIP_TYPE_ID.getValue()));
        assertNull(command.getClientRelationshipTypeId());
        assertFalse(command.hasParameter(GuarantorJSONinputParams.ADDRESS_LINE_1.getValue()));
        assertNull(command.getAddressLine1());
    }

    @Test
    void rejectsBlankJson() {
        assertThrows(InvalidJsonException.class, () -> underTest.commandFromApiJson("  "));
    }

    @Test
    void validatesZeroClientRelationshipTypeIdOnUpdate() {
        final String json = """
                {
                  "clientRelationshipTypeId": 0,
                  "entityId": 10,
                  "locale": "en"
                }
                """;

        final GuarantorCommand command = underTest.commandFromApiJson(json);

        assertThrows(PlatformApiDataValidationException.class, command::validateForUpdate);
    }
}
