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

import static org.apache.fineract.query.QMProvisioningHistory.mProvisioningHistory;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import java.sql.Date;
import java.util.Objects;
import org.apache.fineract.accounting.provisioning.data.ProvisioningEntryData;
import org.apache.fineract.query.QMAppuser;

public final class ProvisioningEntryProjection extends MappingProjection<ProvisioningEntryData> {

    private final QMAppuser createdUser;
    private final QMAppuser modifiedUser;
    private final QMAppuser approvedUser;
    private final QMAppuser rejectedUser;

    public ProvisioningEntryProjection(final QMAppuser createdUser, final QMAppuser modifiedUser, final QMAppuser approvedUser,
            final QMAppuser rejectedUser) {
        super(ProvisioningEntryData.class, mProvisioningHistory.id, mProvisioningHistory.journalEntryCreated,
                mProvisioningHistory.statusEnum, mProvisioningHistory.createdbyId, mProvisioningHistory.createdDate, createdUser.username,
                mProvisioningHistory.lastmodifiedbyId, modifiedUser.username, mProvisioningHistory.approvedbyId, approvedUser.username,
                mProvisioningHistory.approvedOnDate, mProvisioningHistory.rejectedbyId, rejectedUser.username,
                mProvisioningHistory.rejectedOnDate);
        this.createdUser = createdUser;
        this.modifiedUser = modifiedUser;
        this.approvedUser = approvedUser;
        this.rejectedUser = rejectedUser;
    }

    @Override
    protected ProvisioningEntryData map(final Tuple row) {
        final Date createdDate = row.get(mProvisioningHistory.createdDate);
        final Integer statusEnum = row.get(mProvisioningHistory.statusEnum);
        final Date approvedOnDate = row.get(mProvisioningHistory.approvedOnDate);
        final Date rejectedOnDate = row.get(mProvisioningHistory.rejectedOnDate);
        return new ProvisioningEntryData().setId(row.get(mProvisioningHistory.id))
                .setJournalEntry(Boolean.TRUE.equals(row.get(mProvisioningHistory.journalEntryCreated)))
                .setStatus(statusEnum == null ? null : ProvisioningEntryStatus.fromInt(statusEnum).toEnumOptionData())
                .setCreatedById(Objects.requireNonNullElse(row.get(mProvisioningHistory.createdbyId), 0L))
                .setCreatedDate(createdDate == null ? null : createdDate.toLocalDate()).setCreatedUser(row.get(createdUser.username))
                .setModifiedById(Objects.requireNonNullElse(row.get(mProvisioningHistory.lastmodifiedbyId), 0L))
                .setModifiedUser(row.get(modifiedUser.username)).setApprovedById(row.get(mProvisioningHistory.approvedbyId))
                .setApprovedUser(row.get(approvedUser.username))
                .setApprovedOnDate(approvedOnDate == null ? null : approvedOnDate.toLocalDate())
                .setRejectedById(row.get(mProvisioningHistory.rejectedbyId)).setRejectedUser(row.get(rejectedUser.username))
                .setRejectedOnDate(rejectedOnDate == null ? null : rejectedOnDate.toLocalDate());
    }
}
