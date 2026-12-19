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
package org.apache.fineract.portfolio.loanaccount.guarantor.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.Collections;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.junit.jupiter.api.Test;

class GuarantorTest {

    @Test
    void createNewInternalGuarantorClearsExternalFields() {
        final Loan loan = mock(Loan.class);
        final CodeValue relationship = mock(CodeValue.class);

        final Guarantor guarantor = Guarantor.createNew(loan, relationship, GuarantorType.CUSTOMER.getValue(), 42L, "John", "Doe",
                LocalDate.of(1990, 1, 15), "Line 1", "Line 2", "Austin", "TX", "US", "78701", "555-0100", "555-0101", "Note", true,
                Collections.emptyList());

        assertTrue(guarantor.isExistingCustomer());
        assertFalse(guarantor.isExternalGuarantor());
        assertEquals(42L, guarantor.getEntityId());
        assertSame(relationship, guarantor.getClientRelationshipType());
        assertTrue(guarantor.isActive());
        assertNull(guarantor.getFirstname());
        assertNull(guarantor.getLastname());
        assertNull(guarantor.getDateOfBirth());
        assertNull(guarantor.getAddressLine1());
        assertNull(guarantor.getAddressLine2());
        assertNull(guarantor.getCity());
        assertNull(guarantor.getState());
        assertNull(guarantor.getCountry());
        assertNull(guarantor.getZip());
        assertNull(guarantor.getHousePhoneNumber());
        assertNull(guarantor.getMobilePhoneNumber());
        assertNull(guarantor.getComment());
    }

    @Test
    void createNewExternalGuarantorPopulatesFieldsAndNormalizesEmptyStringsToNull() {
        final Loan loan = mock(Loan.class);
        final CodeValue relationship = mock(CodeValue.class);
        final LocalDate dob = LocalDate.of(1988, 5, 20);

        final Guarantor guarantor = Guarantor.createNew(loan, relationship, GuarantorType.EXTERNAL.getValue(), null, "Jane", "Doe", dob,
                "123 Main", "", "Denver", "CO", "US", "", "555-0199", "555-0188", "", true, Collections.emptyList());

        assertTrue(guarantor.isExternalGuarantor());
        assertEquals("Jane", guarantor.getFirstname());
        assertEquals("Doe", guarantor.getLastname());
        assertEquals(dob, guarantor.getDateOfBirth());
        assertEquals("123 Main", guarantor.getAddressLine1());
        assertNull(guarantor.getAddressLine2());
        assertEquals("Denver", guarantor.getCity());
        assertEquals("CO", guarantor.getState());
        assertEquals("US", guarantor.getCountry());
        assertNull(guarantor.getZip());
        assertEquals("555-0199", guarantor.getHousePhoneNumber());
        assertEquals("555-0188", guarantor.getMobilePhoneNumber());
        assertNull(guarantor.getComment());
    }

    @Test
    void updatesExternalFieldsAndClearsEntityIdOnlyForExternalGuarantor() {
        final Loan loan = mock(Loan.class);
        final CodeValue initialRelationship = mock(CodeValue.class);
        final CodeValue updatedRelationship = mock(CodeValue.class);
        final LocalDate updatedDob = LocalDate.of(1992, 7, 10);

        final Guarantor externalGuarantor = Guarantor.createNew(loan, initialRelationship, GuarantorType.EXTERNAL.getValue(), 99L, "Jane",
                "Doe", LocalDate.of(1990, 1, 1), "Old 1", "Old 2", "Old City", "Old State", "Old Country", "00000", "111", "222", "Old",
                true, Collections.emptyList());

        externalGuarantor.updateFirstname("Janet");
        externalGuarantor.updateLastname("Smith");
        externalGuarantor.updateDateOfBirth(updatedDob);
        externalGuarantor.updateAddressLine1("New 1");
        externalGuarantor.updateAddressLine2("New 2");
        externalGuarantor.updateCity("New City");
        externalGuarantor.updateState("New State");
        externalGuarantor.updateCountry("New Country");
        externalGuarantor.updateZip("99999");
        externalGuarantor.updateHousePhoneNumber("333");
        externalGuarantor.updateMobilePhoneNumber("444");
        externalGuarantor.updateComment("");
        externalGuarantor.clearEntityId();
        externalGuarantor.updateClientRelationshipType(updatedRelationship);

        assertNull(externalGuarantor.getEntityId());
        assertSame(updatedRelationship, externalGuarantor.getClientRelationshipType());
        assertEquals("Janet", externalGuarantor.getFirstname());
        assertEquals("Smith", externalGuarantor.getLastname());
        assertEquals(updatedDob, externalGuarantor.getDateOfBirth());
        assertEquals("New 1", externalGuarantor.getAddressLine1());
        assertEquals("New 2", externalGuarantor.getAddressLine2());
        assertEquals("New City", externalGuarantor.getCity());
        assertEquals("New State", externalGuarantor.getState());
        assertEquals("New Country", externalGuarantor.getCountry());
        assertEquals("99999", externalGuarantor.getZip());
        assertEquals("333", externalGuarantor.getHousePhoneNumber());
        assertEquals("444", externalGuarantor.getMobilePhoneNumber());
        assertEquals("", externalGuarantor.getComment());
    }

    @Test
    void ignoresExternalFieldUpdatesAndClearEntityIdForInternalGuarantor() {
        final Loan loan = mock(Loan.class);
        final CodeValue relationship = mock(CodeValue.class);
        final CodeValue newRelationship = mock(CodeValue.class);
        final Guarantor internalGuarantor = Guarantor.createNew(loan, relationship, GuarantorType.STAFF.getValue(), 15L, null, null, null,
                null, null, null, null, null, null, null, null, null, true, Collections.emptyList());

        internalGuarantor.updateFirstname("Ignored");
        internalGuarantor.updateCity("Ignored City");
        internalGuarantor.updateDateOfBirth(LocalDate.of(1995, 3, 4));
        internalGuarantor.clearEntityId();
        internalGuarantor.updateClientRelationshipType(newRelationship);

        assertEquals(15L, internalGuarantor.getEntityId());
        assertSame(newRelationship, internalGuarantor.getClientRelationshipType());
        assertNull(internalGuarantor.getFirstname());
        assertNull(internalGuarantor.getCity());
        assertNull(internalGuarantor.getDateOfBirth());
    }
}
