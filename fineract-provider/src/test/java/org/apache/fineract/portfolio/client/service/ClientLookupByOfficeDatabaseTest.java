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

import static org.apache.fineract.query.QMClient.mClient;
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.portfolio.client.mapper.ClientMapper;
import org.apache.fineract.portfolio.collateralmanagement.service.ClientCollateralReadService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ClientReadPlatformServiceImpl.class)
@Transactional
class ClientLookupByOfficeDatabaseTest extends QuerydslDatabaseTest {

    private static final long OFFICE = 3_782_001L;
    private static final long OTHER_OFFICE = 3_782_002L;
    private static final long OFFICE_WITHOUT_CLIENTS = 3_782_003L;
    private static final long CLIENT = 3_782_001L;
    private static final Timestamp AUDIT_TIME = Timestamp.valueOf("2025-06-15 12:00:00");

    private final ClientReadPlatformService service;
    private final SQLQueryFactory queryFactory;

    @MockitoBean
    private PlatformSecurityContext context;
    @MockitoBean
    private CodeValueReadPlatformService codeValueReadPlatformService;
    @MockitoBean
    private PaginationHelper paginationHelper;
    @MockitoBean
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @MockitoBean
    private ColumnValidator columnValidator;
    @MockitoBean
    private ClientCollateralReadService clientCollateralReadService;
    @MockitoBean
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @MockitoBean
    private ClientNonPersonRepositoryWrapper clientNonPersonRepositoryWrapper;
    @MockitoBean
    private ClientMapper clientMapper;
    @MockitoBean
    private InputValidator inputValidator;

    @BeforeEach
    void insertClients() {
        insertOffice(OFFICE, "Lookup office");
        insertOffice(OTHER_OFFICE, "Other office");
        insertOffice(OFFICE_WITHOUT_CLIENTS, "Empty office");

        insertClient(CLIENT, OFFICE, "Pending client", ClientStatus.PENDING);
        insertClient(CLIENT + 1, OFFICE, "Active client", ClientStatus.ACTIVE);
        insertClient(CLIENT + 2, OFFICE, "Closed client", ClientStatus.CLOSED);
        insertClient(CLIENT + 3, OFFICE, "Rejected client", ClientStatus.REJECTED);
        insertClient(CLIENT + 4, OFFICE, "Withdrawn client", ClientStatus.WITHDRAWN);
        insertClient(CLIENT + 5, OTHER_OFFICE, "Client of other office", ClientStatus.ACTIVE);
    }

    @Test
    void returnsAllClientsOfTheOfficeExceptClosedOnes() {
        final Collection<ClientData> clients = service.retrieveAllForLookupByOfficeId(OFFICE);

        assertThat(clients).extracting(ClientData::getId, ClientData::getDisplayName, ClientData::getOfficeId, ClientData::getOfficeName)
                .containsExactlyInAnyOrder(tuple(CLIENT, "Pending client", OFFICE, "Lookup office"),
                        tuple(CLIENT + 1, "Active client", OFFICE, "Lookup office"),
                        tuple(CLIENT + 3, "Rejected client", OFFICE, "Lookup office"),
                        tuple(CLIENT + 4, "Withdrawn client", OFFICE, "Lookup office"));
    }

    @Test
    void returnsNoClientsWhenTheOfficeHasNone() {
        assertThat(service.retrieveAllForLookupByOfficeId(OFFICE_WITHOUT_CLIENTS)).isEmpty();
    }

    @Test
    void returnsNoClientsWithoutAnOffice() {
        assertThat(service.retrieveAllForLookupByOfficeId(null)).isEmpty();
    }

    private void insertOffice(final long id, final String name) {
        queryFactory.insert(mOffice).set(mOffice.id, id).set(mOffice.name, name).set(mOffice.hierarchy, "." + id + ".")
                .set(mOffice.openingDate, Date.valueOf("2025-01-01")).execute();
    }

    private void insertClient(final long id, final long officeId, final String displayName, final ClientStatus status) {
        queryFactory.insert(mClient).set(mClient.id, id).set(mClient.accountNo, "lookup-" + id).set(mClient.officeId, officeId)
                .set(mClient.displayName, displayName).set(mClient.statusEnum, status.getValue()).set(mClient.isStaff, false)
                .set(mClient.createdBy, 1L).set(mClient.createdOnUtc, AUDIT_TIME).set(mClient.lastModifiedBy, 1L)
                .set(mClient.lastModifiedOnUtc, AUDIT_TIME).execute();
    }
}
