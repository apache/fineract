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
package org.apache.fineract.infrastructure.security.domain;

import java.util.concurrent.ConcurrentHashMap;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.OTPRequest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import org.springframework.util.Assert;

@Repository
@ConditionalOnProperty("fineract.security.2fa.enabled")
@SuppressWarnings({ "MemberName" })
public class OTPRequestRepository {

    private static final ConcurrentHashMap<UserKey, OTPRequest> OTT_REQUESTS = new ConcurrentHashMap<>();

    public OTPRequest getOTPRequestForUser(AppUser user) {
        Assert.notNull(user, "User must not be null");

        return OTT_REQUESTS.get(UserKey.of(user));
    }

    public void addOTPRequest(AppUser user, OTPRequest request) {
        Assert.notNull(user, "User must not be null");
        Assert.notNull(request, "Request must not be null");
        OTT_REQUESTS.put(UserKey.of(user), request);
    }

    public void deleteOTPRequestForUser(AppUser user) {
        OTT_REQUESTS.remove(UserKey.of(user));
    }

    /**
     * User ids are only unique within a tenant.
     */
    private record UserKey(String tenantIdentifier, Long userId) {

        static UserKey of(final AppUser user) {
            return new UserKey(ThreadLocalContextUtil.getTenant().getTenantIdentifier(), user.getId());
        }
    }
}
