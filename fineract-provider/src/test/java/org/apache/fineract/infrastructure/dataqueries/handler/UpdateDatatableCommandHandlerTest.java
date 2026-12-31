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
package org.apache.fineract.infrastructure.dataqueries.handler;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableNotFoundException;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableUtil;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableWriteService;
import org.junit.jupiter.api.Test;

class UpdateDatatableCommandHandlerTest {

    private final DatatableWriteService writeService = mock(DatatableWriteService.class);
    private final DatatableUtil datatableUtil = mock(DatatableUtil.class);
    private final JsonCommand command = mock(JsonCommand.class);
    private final UpdateDatatableCommandHandler underTest = new UpdateDatatableCommandHandler(writeService, datatableUtil);

    @Test
    void onlyARegisteredTableCanBeChanged() {
        when(command.getUrl()).thenReturn("/datatables/m_client");
        when(datatableUtil.validateDatatableRegistered("m_client")).thenThrow(new DatatableNotFoundException("m_client"));

        assertThatThrownBy(() -> underTest.processCommand(command)).isInstanceOf(DatatableNotFoundException.class);

        verifyNoInteractions(writeService);
    }

    @Test
    void aRegisteredTableIsChanged() {
        when(command.getUrl()).thenReturn("/datatables/dt_client");

        underTest.processCommand(command);

        verify(writeService).updateDatatable("dt_client", command);
    }
}
