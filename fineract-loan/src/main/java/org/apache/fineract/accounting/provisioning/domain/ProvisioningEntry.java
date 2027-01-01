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
package org.apache.fineract.accounting.provisioning.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.apache.fineract.accounting.provisioning.exception.InvalidProvisioningEntryStateTransitionException;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.useradministration.domain.AppUser;

@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
@Entity
@Table(name = "m_provisioning_history")
public class ProvisioningEntry extends AbstractPersistableCustom<Long> {

    @Column(name = "journal_entry_created")
    private Boolean isJournalEntryCreated;

    @Column(name = "status_enum", nullable = false)
    private Integer statusEnum = ProvisioningEntryStatus.DRAFT.getValue();

    @Column(name = "approved_on_date")
    private LocalDate approvedOnDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approvedby_id")
    private AppUser approvedByUser;

    @Column(name = "rejected_on_date")
    private LocalDate rejectedOnDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejectedby_id")
    private AppUser rejectedByUser;

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "entry", orphanRemoval = true, fetch = FetchType.EAGER)
    private Set<LoanProductProvisioningEntry> provisioningEntries = new HashSet<>();

    @OneToOne
    @JoinColumn(name = "createdby_id")
    private AppUser createdBy;

    @Column(name = "created_date")
    private LocalDate createdDate;

    @OneToOne
    @JoinColumn(name = "lastmodifiedby_id")
    private AppUser lastModifiedBy;

    @Column(name = "lastmodified_date")
    private LocalDate lastModifiedDate;

    public void setProvisioningEntries(Collection<LoanProductProvisioningEntry> provisioningEntries) {
        if (this.provisioningEntries == null) {
            this.provisioningEntries = new HashSet<>();
        }
        this.provisioningEntries.addAll(provisioningEntries);
    }

    public Collection<LoanProductProvisioningEntry> getLoanProductProvisioningEntries() {
        return this.provisioningEntries;
    }

    public ProvisioningEntryStatus status() {
        return ProvisioningEntryStatus.fromInt(this.statusEnum);
    }

    public void approve(final AppUser approvedByUser, final LocalDate approvedOnDate) {
        if (!status().isDraft()) {
            throw new InvalidProvisioningEntryStateTransitionException("approve", "not.in.draft.state",
                    "Provisioning entry with id `" + getId() + "` cannot be approved because it is not in draft status.", getId());
        }
        if (this.createdBy != null && approvedByUser != null && this.createdBy.getId() != null
                && Objects.equals(this.createdBy.getId(), approvedByUser.getId())) {
            throw new InvalidProvisioningEntryStateTransitionException("approve", "cannot.self.approve",
                    "Provisioning entry with id `" + getId() + "` cannot be approved by the user who created it.", getId());
        }
        validateActionDate("approve", approvedOnDate);
        this.approvedByUser = approvedByUser;
        this.approvedOnDate = approvedOnDate;
        this.statusEnum = ProvisioningEntryStatus.APPROVED.getValue();
        this.lastModifiedBy = approvedByUser;
        this.lastModifiedDate = approvedOnDate;
    }

    public void reject(final AppUser rejectedByUser, final LocalDate rejectedOnDate) {
        if (!status().isDraft()) {
            throw new InvalidProvisioningEntryStateTransitionException("reject", "not.in.draft.state",
                    "Provisioning entry with id `" + getId() + "` cannot be rejected because it is not in draft status.", getId());
        }
        validateActionDate("reject", rejectedOnDate);
        this.rejectedByUser = rejectedByUser;
        this.rejectedOnDate = rejectedOnDate;
        this.statusEnum = ProvisioningEntryStatus.REJECTED.getValue();
        this.lastModifiedBy = rejectedByUser;
        this.lastModifiedDate = rejectedOnDate;
    }

    public void undoApproval(final AppUser modifiedByUser, final LocalDate modifiedDate) {
        if (!status().isApproved()) {
            throw new InvalidProvisioningEntryStateTransitionException("undo.approval", "not.in.approved.state",
                    "Provisioning entry with id `" + getId() + "` cannot have its approval undone because it is not approved.", getId());
        }
        if (Boolean.TRUE.equals(this.isJournalEntryCreated)) {
            throw new InvalidProvisioningEntryStateTransitionException("undo.approval", "journal.entries.already.created",
                    "Provisioning entry with id `" + getId() + "` cannot have its approval undone because journal entries have "
                            + "already been created for it.",
                    getId());
        }
        this.approvedByUser = null;
        this.approvedOnDate = null;
        this.statusEnum = ProvisioningEntryStatus.DRAFT.getValue();
        this.lastModifiedBy = modifiedByUser;
        this.lastModifiedDate = modifiedDate;
    }

    public void validateCanBeRegenerated() {
        if (Boolean.TRUE.equals(this.isJournalEntryCreated) || (!status().isDraft() && !status().isRejected())) {
            throw new InvalidProvisioningEntryStateTransitionException("recreate", "not.in.draft.or.rejected.state",
                    "Provisioning entry with id `" + getId() + "` cannot be regenerated because it is not in draft or rejected status.",
                    getId());
        }
    }

    public void resetRejectedToDraft(final AppUser modifiedByUser, final LocalDate modifiedDate) {
        if (status().isRejected()) {
            this.rejectedByUser = null;
            this.rejectedOnDate = null;
            this.statusEnum = ProvisioningEntryStatus.DRAFT.getValue();
        }
        this.lastModifiedBy = modifiedByUser;
        this.lastModifiedDate = modifiedDate;
    }

    public void validateCanCreateJournalEntries() {
        if (!status().isApproved()) {
            throw new InvalidProvisioningEntryStateTransitionException("create.journal.entries", "not.in.approved.state",
                    "Provisioning entry with id `" + getId() + "` cannot have journal entries created because it is not approved.",
                    getId());
        }
    }

    private void validateActionDate(final String action, final LocalDate actionDate) {
        if (actionDate == null) {
            return;
        }
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        if (DateUtils.isAfter(actionDate, businessDate)) {
            throw new InvalidProvisioningEntryStateTransitionException(action, "date.in.future",
                    "Action date `" + actionDate + "` cannot be in the future.", actionDate);
        }
        if (this.createdDate != null && DateUtils.isBefore(actionDate, this.createdDate)) {
            throw new InvalidProvisioningEntryStateTransitionException(action, "date.before.entry.date",
                    "Action date `" + actionDate + "` cannot be before provisioning entry date `" + this.createdDate + "`.", actionDate,
                    this.createdDate);
        }
    }

}
