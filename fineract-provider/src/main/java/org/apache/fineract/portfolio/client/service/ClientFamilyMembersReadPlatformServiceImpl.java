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
package org.apache.fineract.portfolio.client.service;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.data.ClientFamilyMembersData;
import org.apache.fineract.portfolio.client.exception.FamilyMemberNotFoundException;
import org.apache.fineract.query.QMCodeValue;
import org.apache.fineract.query.QMFamilyMembers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClientFamilyMembersReadPlatformServiceImpl implements ClientFamilyMembersReadPlatformService {

    private final SQLQueryFactory queryFactory;
    private final PlatformSecurityContext context;
    private final CodeValueReadPlatformService codeValueReadPlatformService;

    private final QMFamilyMembers fmb = new QMFamilyMembers("fmb");
    private final QMCodeValue relationship = new QMCodeValue("relationship");
    private final QMCodeValue maritalStatus = new QMCodeValue("maritalStatus");
    private final QMCodeValue gender = new QMCodeValue("gender");
    private final QMCodeValue profession = new QMCodeValue("profession");

    @Autowired
    public ClientFamilyMembersReadPlatformServiceImpl(final PlatformSecurityContext context, final SQLQueryFactory queryFactory,
            final CodeValueReadPlatformService codeValueReadPlatformService) {
        this.context = context;
        this.queryFactory = queryFactory;
        this.codeValueReadPlatformService = codeValueReadPlatformService;
    }

    private SQLQuery<Tuple> familyMembersQuery() {
        return queryFactory
                .select(fmb.id, fmb.clientId, fmb.firstname, fmb.middlename, fmb.lastname, fmb.qualification, fmb.mobileNumber, fmb.age,
                        fmb.isDependent, relationship.codeValue, fmb.relationshipCvId, maritalStatus.codeValue, fmb.maritalStatusCvId,
                        gender.codeValue, fmb.genderCvId, fmb.dateOfBirth, profession.codeValue, fmb.professionCvId)
                .from(fmb).leftJoin(relationship).on(fmb.relationshipCvId.eq(relationship.id)).leftJoin(maritalStatus)
                .on(fmb.maritalStatusCvId.eq(maritalStatus.id)).leftJoin(gender).on(fmb.genderCvId.eq(gender.id)).leftJoin(profession)
                .on(fmb.professionCvId.eq(profession.id));
    }

    private ClientFamilyMembersData mapFamilyMember(final Tuple row) {
        final long id = getLong(row.get(fmb.id));
        final long clientId = getLong(row.get(fmb.clientId));
        final String firstName = row.get(fmb.firstname);
        final String middleName = row.get(fmb.middlename);
        final String lastName = row.get(fmb.lastname);
        final String qualification = row.get(fmb.qualification);
        final String mobileNumber = row.get(fmb.mobileNumber);
        final long age = getLong(row.get(fmb.age));
        final boolean isDependent = Boolean.TRUE.equals(row.get(fmb.isDependent));
        final String relationshipValue = row.get(relationship.codeValue);
        final long relationshipId = getLong(row.get(fmb.relationshipCvId));
        final String maritalStatusValue = row.get(maritalStatus.codeValue);
        final long maritalStatusId = getLong(row.get(fmb.maritalStatusCvId));
        final String genderValue = row.get(gender.codeValue);
        final long genderId = getLong(row.get(fmb.genderCvId));
        final Date dateOfBirthValue = row.get(fmb.dateOfBirth);
        final LocalDate dateOfBirth = dateOfBirthValue == null ? null : dateOfBirthValue.toLocalDate();
        final String professionValue = row.get(profession.codeValue);
        final long professionId = getLong(row.get(fmb.professionCvId));

        return ClientFamilyMembersData.builder().id(id).clientId(clientId).firstName(firstName).middleName(middleName).lastName(lastName)
                .qualification(qualification).mobileNumber(mobileNumber).age(age).isDependent(isDependent).relationship(relationshipValue)
                .relationshipId(relationshipId).maritalStatus(maritalStatusValue).maritalStatusId(maritalStatusId).gender(genderValue)
                .genderId(genderId).dateOfBirth(dateOfBirth).profession(professionValue).professionId(professionId).build();
    }

    private long getLong(final Number value) {
        return value == null ? 0L : value.longValue();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClientFamilyMembersData> getClientFamilyMembers(final long clientId) {
        this.context.authenticatedUser();

        return familyMembersQuery().where(fmb.clientId.eq(clientId)).fetch().stream().map(this::mapFamilyMember).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ClientFamilyMembersData getClientFamilyMember(final long clientId, final long familyMemberId) {
        this.context.authenticatedUser();

        final Tuple row = familyMembersQuery().where(fmb.clientId.eq(clientId), fmb.id.eq(familyMemberId)).fetchOne();

        if (row == null) {
            throw new FamilyMemberNotFoundException(familyMemberId, clientId, null);
        }

        return mapFamilyMember(row);
    }

    @Override
    public ClientFamilyMembersData retrieveTemplate() {

        final List<CodeValueData> maritalStatusOptions = new ArrayList<>(
                this.codeValueReadPlatformService.retrieveCodeValuesByCode("MARITAL STATUS"));

        final List<CodeValueData> genderOptions = new ArrayList<>(this.codeValueReadPlatformService.retrieveCodeValuesByCode("Gender"));

        final List<CodeValueData> relationshipOptions = new ArrayList<>(
                this.codeValueReadPlatformService.retrieveCodeValuesByCode("RELATIONSHIP"));

        final List<CodeValueData> professionOptions = new ArrayList<>(
                this.codeValueReadPlatformService.retrieveCodeValuesByCode("PROFESSION"));

        return ClientFamilyMembersData.builder().relationshipIdOptions(relationshipOptions).genderIdOptions(genderOptions)
                .maritalStatusIdOptions(maritalStatusOptions).professionIdOptions(professionOptions).build();
    }

}
