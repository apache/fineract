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
package org.apache.fineract.portfolio.account.api;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.account.data.AccountTransferData;
import org.apache.fineract.portfolio.account.data.request.AccountTransSearchParam;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountTransfersApiResourceTest {

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private DefaultToApiJsonSerializer<AccountTransferData> toApiJsonSerializer;

    @Mock
    private PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @Mock
    private AccountTransfersReadPlatformService accountTransfersReadPlatformService;

    @Mock
    private AppUser appUser;

    @InjectMocks
    private AccountTransfersApiResource underTest;

    @Test
    void templateForwardsFromOfficeIdWhenFromAccountIdIsNull() {
        final AccountTransSearchParam params = new AccountTransSearchParam(1L, null, null, 2, null, null, null, null);
        final AccountTransferData expected = mock(AccountTransferData.class);
        when(context.authenticatedUser()).thenReturn(appUser);
        when(accountTransfersReadPlatformService.retrieveTemplate(1L, null, null, 2, null, null, null, null)).thenReturn(expected);

        final AccountTransferData result = underTest.template(params);

        assertSame(expected, result);
        verify(appUser).validateHasReadPermission(AccountTransfersApiConstants.ACCOUNT_TRANSFER_RESOURCE_NAME);
        verify(accountTransfersReadPlatformService).retrieveTemplate(1L, null, null, 2, null, null, null, null);
    }

    @Test
    void templateForwardsAllSearchParametersInOrder() {
        final AccountTransSearchParam params = new AccountTransSearchParam(1L, 2L, 3L, 2, 4L, 5L, 6L, 1);
        final AccountTransferData expected = mock(AccountTransferData.class);
        when(context.authenticatedUser()).thenReturn(appUser);
        when(accountTransfersReadPlatformService.retrieveTemplate(1L, 2L, 3L, 2, 4L, 5L, 6L, 1)).thenReturn(expected);

        final AccountTransferData result = underTest.template(params);

        assertSame(expected, result);
        verify(appUser).validateHasReadPermission(AccountTransfersApiConstants.ACCOUNT_TRANSFER_RESOURCE_NAME);
        verify(accountTransfersReadPlatformService).retrieveTemplate(1L, 2L, 3L, 2, 4L, 5L, 6L, 1);
    }

    @Test
    void templateRefundByTransferForwardsFromOfficeIdWhenFromAccountIdIsNull() {
        final AccountTransSearchParam params = new AccountTransSearchParam(1L, null, null, 1, null, null, null, null);
        final AccountTransferData expected = mock(AccountTransferData.class);
        when(context.authenticatedUser()).thenReturn(appUser);
        when(accountTransfersReadPlatformService.retrieveRefundByTransferTemplate(1L, null, null, 1, null, null, null, null))
                .thenReturn(expected);

        final AccountTransferData result = underTest.templateRefundByTransfer(params);

        assertSame(expected, result);
        verify(appUser).validateHasReadPermission(AccountTransfersApiConstants.ACCOUNT_TRANSFER_RESOURCE_NAME);
        verify(accountTransfersReadPlatformService).retrieveRefundByTransferTemplate(1L, null, null, 1, null, null, null, null);
    }

    @Test
    void templateRefundByTransferForwardsAllSearchParametersInOrder() {
        final AccountTransSearchParam params = new AccountTransSearchParam(1L, 2L, 3L, 1, 4L, 5L, 6L, 2);
        final AccountTransferData expected = mock(AccountTransferData.class);
        when(context.authenticatedUser()).thenReturn(appUser);
        when(accountTransfersReadPlatformService.retrieveRefundByTransferTemplate(1L, 2L, 3L, 1, 4L, 5L, 6L, 2)).thenReturn(expected);

        final AccountTransferData result = underTest.templateRefundByTransfer(params);

        assertSame(expected, result);
        verify(appUser).validateHasReadPermission(AccountTransfersApiConstants.ACCOUNT_TRANSFER_RESOURCE_NAME);
        verify(accountTransfersReadPlatformService).retrieveRefundByTransferTemplate(1L, 2L, 3L, 1, 4L, 5L, 6L, 2);
    }
}
