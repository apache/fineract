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
package org.apache.fineract.portfolio.transfer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.portfolio.client.exception.ClientNotActiveException;
import org.apache.fineract.portfolio.transfer.data.TransfersDataValidator;
import org.apache.fineract.portfolio.transfer.exception.ClientNotAwaitingTransferApprovalException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The commands of a client transfer are only for clients in the matching state.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClientTransferStatusTest {

    private static final Long CLIENT_ID = 5L;

    @Mock
    private ClientRepositoryWrapper clientRepositoryWrapper;
    @Mock
    private OfficeRepositoryWrapper officeRepository;
    @Mock
    private TransfersDataValidator transfersDataValidator;
    @Mock
    private JsonCommand command;
    @Mock
    private Client client;

    @InjectMocks
    private TransferWritePlatformServiceJpaRepositoryImpl underTest;

    @BeforeEach
    void setUp() {
        final Office source = mock(Office.class);
        when(source.getId()).thenReturn(1L);
        final Office destination = mock(Office.class);
        when(destination.getId()).thenReturn(2L);
        when(command.longValueOfParameterNamed(anyString())).thenReturn(2L);
        when(officeRepository.findOneWithNotFoundDetection(anyLong())).thenReturn(destination);
        when(client.getId()).thenReturn(CLIENT_ID);
        when(client.getOffice()).thenReturn(source);
        when(clientRepositoryWrapper.findOneWithNotFoundDetection(CLIENT_ID)).thenReturn(client);
        when(clientRepositoryWrapper.findOneWithNotFoundDetection(anyLong(), anyBoolean())).thenReturn(client);
    }

    @ParameterizedTest
    @EnumSource(value = ClientStatus.class, names = "TRANSFER_IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
    void onlyAProposedTransferCanBeRejected(final ClientStatus status) {
        useStatus(status);

        assertThatThrownBy(() -> underTest.rejectClientTransfer(CLIENT_ID, command))
                .isInstanceOf(ClientNotAwaitingTransferApprovalException.class);

        verifyUnchanged();
    }

    @ParameterizedTest
    @EnumSource(value = ClientStatus.class, names = { "ACTIVE", "TRANSFER_ON_HOLD" }, mode = EnumSource.Mode.EXCLUDE)
    void onlyAnActiveClientCanBeProposed(final ClientStatus status) {
        useStatus(status);

        assertThatThrownBy(() -> underTest.proposeClientTransfer(CLIENT_ID, command)).isInstanceOf(ClientNotActiveException.class);
        assertThatThrownBy(() -> underTest.proposeAndAcceptClientTransfer(CLIENT_ID, command)).isInstanceOf(ClientNotActiveException.class);

        verifyUnchanged();
    }

    // the mocks end the request after the status check
    @ParameterizedTest
    @EnumSource(value = ClientStatus.class, names = { "ACTIVE", "TRANSFER_ON_HOLD", "TRANSFER_IN_PROGRESS" })
    void theOtherRequestsPassTheStatusCheck(final ClientStatus status) {
        useStatus(status);

        if (status.isTransferInProgress()) {
            assertThat(catchThrowable(() -> underTest.rejectClientTransfer(CLIENT_ID, command)))
                    .isNotInstanceOf(ClientNotAwaitingTransferApprovalException.class);
        } else {
            assertThat(catchThrowable(() -> underTest.proposeClientTransfer(CLIENT_ID, command)))
                    .isNotInstanceOf(ClientNotActiveException.class);
        }
    }

    private void useStatus(final ClientStatus status) {
        when(client.isActive()).thenReturn(status.isActive());
        when(client.isTransferInProgress()).thenReturn(status.isTransferInProgress());
        when(client.isTransferOnHold()).thenReturn(status.isTransferOnHold());
    }

    private void verifyUnchanged() {
        verify(client, never()).setStatus(any());
        verify(clientRepositoryWrapper, never()).saveAndFlush(any());
    }
}
