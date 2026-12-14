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
package org.apache.fineract.cob.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import org.apache.fineract.cob.data.IsCatchUpRunningDTO;
import org.apache.fineract.cob.service.COBCatchUpService;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.junit.jupiter.api.Test;

class COBCatchUpExecutorHelperTest {

    private final COBCatchUpService catchUpService = mock(COBCatchUpService.class);

    @Test
    void aCatchUpRequestedWhileOneIsRunningIsRefusedWithAMessage() {
        when(catchUpService.isCatchUpRunning()).thenReturn(new IsCatchUpRunningDTO(true, LocalDate.of(2026, 12, 7)));

        Response response = COBCatchUpExecutorHelper.executeLoanCOBCatchUp(catchUpService);

        assertThat(response.getStatus()).isEqualTo(400);
        ApiGlobalErrorResponse body = (ApiGlobalErrorResponse) response.getEntity();
        assertThat(body.getUserMessageGlobalisationCode()).isEqualTo("error.msg.cob.catch.up.already.running");
        assertThat(body.getDefaultUserMessage()).isEqualTo(
                "A COB catch-up is already running (processing 2026-12-07). Wait for it to finish before starting another one.");
        assertThat(body.getErrors()).singleElement()
                .satisfies(error -> assertThat(error.getUserMessageGlobalisationCode()).isEqualTo(body.getUserMessageGlobalisationCode()));
        assertThat(body.getDefaultUserMessage()).hasSizeLessThan(256);
        verify(catchUpService, never()).unlockHardLockedLoans();
        verify(catchUpService, never()).executeLoanCOBCatchUp();
    }

    @Test
    void theMessageOmitsAnUnknownProcessingDate() {
        when(catchUpService.isCatchUpRunning()).thenReturn(new IsCatchUpRunningDTO(true, null));

        Response response = COBCatchUpExecutorHelper.executeLoanCOBCatchUp(catchUpService);

        assertThat(((ApiGlobalErrorResponse) response.getEntity()).getDefaultUserMessage())
                .isEqualTo("A COB catch-up is already running. Wait for it to finish before starting another one.");
    }
}
