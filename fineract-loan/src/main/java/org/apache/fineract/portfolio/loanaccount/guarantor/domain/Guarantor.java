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

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;

@Entity
@Table(name = "m_guarantor")
public class Guarantor extends AbstractPersistableCustom<Long> {

    @Getter
    @ManyToOne
    @JoinColumn(name = "loan_id", nullable = false)
    private Loan loan;

    @Getter
    @ManyToOne
    @JoinColumn(name = "client_reln_cv_id", nullable = false)
    private CodeValue clientRelationshipType;

    @Getter
    @Column(name = "type_enum", nullable = false)
    private Integer gurantorType;

    @Getter
    @Column(name = "entity_id")
    private Long entityId;

    @Getter
    @Column(name = "firstname", length = 50)
    private String firstname;

    @Getter
    @Column(name = "lastname", length = 50)
    private String lastname;

    @Getter
    @Column(name = "dob")
    private LocalDate dateOfBirth;

    @Getter
    @Column(name = "address_line_1", length = 500)
    private String addressLine1;

    @Getter
    @Column(name = "address_line_2", length = 500)
    private String addressLine2;

    @Getter
    @Column(name = "city", length = 50)
    private String city;

    @Getter
    @Column(name = "state", length = 50)
    private String state;

    @Getter
    @Column(name = "country", length = 50)
    private String country;

    @Getter
    @Column(name = "zip", length = 20)
    private String zip;

    @Getter
    @Column(name = "house_phone_number", length = 20)
    private String housePhoneNumber;

    @Getter
    @Column(name = "mobile_number", length = 20)
    private String mobilePhoneNumber;

    @Getter
    @Column(name = "comment", length = 500)
    private String comment;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Getter
    @OneToMany(cascade = CascadeType.ALL, mappedBy = "guarantor", orphanRemoval = true, fetch = FetchType.EAGER)
    private List<GuarantorFundingDetails> guarantorFundDetails = new ArrayList<>();

    protected Guarantor() {

    }

    private Guarantor(final Loan loan, final CodeValue clientRelationshipType, final Integer gurantorType, final Long entityId,
            final String firstname, final String lastname, final LocalDate dateOfBirth, final String addressLine1,
            final String addressLine2, final String city, final String state, final String country, final String zip,
            final String housePhoneNumber, final String mobilePhoneNumber, final String comment, final boolean active,
            final List<GuarantorFundingDetails> guarantorFundDetails) {
        this.loan = loan;
        this.clientRelationshipType = clientRelationshipType;
        this.gurantorType = gurantorType;
        this.entityId = entityId;
        this.firstname = StringUtils.defaultIfEmpty(firstname, null);
        this.lastname = StringUtils.defaultIfEmpty(lastname, null);
        this.dateOfBirth = dateOfBirth;
        this.addressLine1 = StringUtils.defaultIfEmpty(addressLine1, null);
        this.addressLine2 = StringUtils.defaultIfEmpty(addressLine2, null);
        this.city = StringUtils.defaultIfEmpty(city, null);
        this.state = StringUtils.defaultIfEmpty(state, null);
        this.country = StringUtils.defaultIfEmpty(country, null);
        this.zip = StringUtils.defaultIfEmpty(zip, null);
        this.housePhoneNumber = StringUtils.defaultIfEmpty(housePhoneNumber, null);
        this.mobilePhoneNumber = StringUtils.defaultIfEmpty(mobilePhoneNumber, null);
        this.comment = StringUtils.defaultIfEmpty(comment, null);
        this.active = active;
        this.guarantorFundDetails.addAll(guarantorFundDetails);
    }

    public static Guarantor createNew(final Loan loan, final CodeValue clientRelationshipType, final Integer guarantorType,
            final Long entityId, final String firstname, final String lastname, final LocalDate dateOfBirth, final String addressLine1,
            final String addressLine2, final String city, final String state, final String country, final String zip,
            final String housePhoneNumber, final String mobilePhoneNumber, final String comment, final boolean active,
            final List<GuarantorFundingDetails> fundingDetails) {
        final List<GuarantorFundingDetails> details = fundingDetails != null ? fundingDetails : List.of();
        if (GuarantorType.EXTERNAL.getValue().equals(guarantorType)) {
            return new Guarantor(loan, clientRelationshipType, guarantorType, entityId, firstname, lastname, dateOfBirth, addressLine1,
                    addressLine2, city, state, country, zip, housePhoneNumber, mobilePhoneNumber, comment, active, details);
        }

        return new Guarantor(loan, clientRelationshipType, guarantorType, entityId, null, null, null, null, null, null, null, null, null,
                null, null, null, active, details);
    }

    public boolean isExistingCustomer() {
        return GuarantorType.CUSTOMER.getValue().equals(this.gurantorType);
    }

    public boolean isExistingEmployee() {
        return GuarantorType.STAFF.getValue().equals(this.gurantorType);
    }

    public boolean isExistingGroup() {
        return GuarantorType.GROUP.getValue().equals(this.gurantorType);
    }

    public boolean isExternalGuarantor() {
        return GuarantorType.EXTERNAL.getValue().equals(this.gurantorType);
    }

    public Long getLoanId() {
        return this.loan.getId();
    }

    public Long getClientId() {
        return this.loan.getClientId();
    }

    public Long getOfficeId() {
        return this.loan.getOfficeId();
    }

    public void updateClientRelationshipType(final CodeValue clientRelationshipType) {
        this.clientRelationshipType = clientRelationshipType;
    }

    public void clearEntityId() {
        if (isExternalGuarantor()) {
            this.entityId = null;
        }
    }

    public void updateFirstname(final String firstname) {
        if (isExternalGuarantor()) {
            this.firstname = firstname;
        }
    }

    public void updateLastname(final String lastname) {
        if (isExternalGuarantor()) {
            this.lastname = lastname;
        }
    }

    public void updateDateOfBirth(final LocalDate dateOfBirth) {
        if (isExternalGuarantor()) {
            this.dateOfBirth = dateOfBirth;
        }
    }

    public void updateAddressLine1(final String addressLine1) {
        if (isExternalGuarantor()) {
            this.addressLine1 = addressLine1;
        }
    }

    public void updateAddressLine2(final String addressLine2) {
        if (isExternalGuarantor()) {
            this.addressLine2 = addressLine2;
        }
    }

    public void updateCity(final String city) {
        if (isExternalGuarantor()) {
            this.city = city;
        }
    }

    public void updateState(final String state) {
        if (isExternalGuarantor()) {
            this.state = state;
        }
    }

    public void updateCountry(final String country) {
        if (isExternalGuarantor()) {
            this.country = country;
        }
    }

    public void updateZip(final String zip) {
        if (isExternalGuarantor()) {
            this.zip = zip;
        }
    }

    public void updateHousePhoneNumber(final String housePhoneNumber) {
        if (isExternalGuarantor()) {
            this.housePhoneNumber = housePhoneNumber;
        }
    }

    public void updateMobilePhoneNumber(final String mobilePhoneNumber) {
        if (isExternalGuarantor()) {
            this.mobilePhoneNumber = mobilePhoneNumber;
        }
    }

    public void updateComment(final String comment) {
        if (isExternalGuarantor()) {
            this.comment = comment;
        }
    }

    public boolean isActive() {
        return this.active;
    }

    public void updateStatus(final boolean status) {
        this.active = status;
    }

    public void addFundingDetails(final List<GuarantorFundingDetails> fundingDetails) {
        this.guarantorFundDetails.addAll(fundingDetails);
    }

    public void updateStatus(final GuarantorFundingDetails guarantorFundingDetails, final GuarantorFundStatusType fundStatusType) {
        guarantorFundingDetails.updateStatus(fundStatusType);
        updateStatus();
    }

    public GuarantorFundingDetails getGuarantorFundingDetail(final Long fundingDetailId) {
        GuarantorFundingDetails guarantorFundingDetails = null;
        for (GuarantorFundingDetails fundingDetails : this.guarantorFundDetails) {
            if (fundingDetails.getId().equals(fundingDetailId)) {
                guarantorFundingDetails = fundingDetails;
                break;
            }
        }
        return guarantorFundingDetails;
    }

    private void updateStatus() {
        boolean isActive = false;
        for (GuarantorFundingDetails guarantorFundingDetails : this.guarantorFundDetails) {
            if (guarantorFundingDetails.getStatus().isActive()) {
                isActive = true;
                break;
            }
        }
        this.active = isActive;
    }

    public boolean hasGuarantor(Long savingsId) {
        if (savingsId == null) {
            return false;
        }
        boolean hasGuarantee = false;
        for (GuarantorFundingDetails guarantorFundingDetails : this.guarantorFundDetails) {
            if (guarantorFundingDetails.getStatus().isActive()
                    && savingsId.equals(guarantorFundingDetails.getLinkedSavingsAccount().getId())) {
                hasGuarantee = true;
                break;
            }
        }
        return hasGuarantee;
    }

    public boolean isSelfGuarantee() {
        return isExistingCustomer() && getEntityId().equals(getClientId());
    }
}
