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
package org.apache.fineract.test.stepdef.share;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.util.Map;
import org.apache.fineract.client.models.AccountRequest;
import org.apache.fineract.client.models.PostAccountsTypeAccountIdResponse;

/**
 * The share account commands that read {@code requestedShares} as a number of shares. The generated client declares it
 * as a list of purchase ids, which is what the approval of additional shares reads.
 */
@Headers({ "Accept: application/json", "Content-Type: application/json" })
public interface ShareAccountCommandsApi {

    @RequestLine("POST /v1/accounts/share/{accountId}?command=applyadditionalshares")
    PostAccountsTypeAccountIdResponse applyAdditionalShares(@Param("accountId") Long accountId, ShareCountRequest request);

    @RequestLine("POST /v1/accounts/share/{accountId}?command=redeemshares")
    PostAccountsTypeAccountIdResponse redeemShares(@Param("accountId") Long accountId, ShareCountRequest request);

    /**
     * Changes a share application. The generated request has no external id, and the generated response cannot read the
     * text that the server returns for a changed {@code requestedShares}.
     */
    @RequestLine("PUT /v1/accounts/share/{accountId}")
    Map<String, Object> updateShareAccount(@Param("accountId") Long accountId, AccountRequest request);

    record ShareCountRequest(String requestedDate, Long requestedShares, String dateFormat, String locale) {
    }
}
