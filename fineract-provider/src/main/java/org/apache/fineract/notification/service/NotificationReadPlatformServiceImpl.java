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
package org.apache.fineract.notification.service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.notification.cache.CacheNotificationResponseHeader;
import org.apache.fineract.notification.data.NotificationData;
import org.apache.fineract.notification.domain.NotificationMapperRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class NotificationReadPlatformServiceImpl implements NotificationReadPlatformService {

    protected final ConcurrentMap<Long, ConcurrentMap<Long, CacheNotificationResponseHeader>> tenantNotificationResponseHeaderCache = //
            new ConcurrentHashMap<>();

    protected final PlatformSecurityContext context;
    protected final NotificationMapperRepository notificationMapperRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean hasUnreadNotifications(Long appUserId) {
        final Long tenantId = ThreadLocalContextUtil.getTenant().getId();
        final long now = System.currentTimeMillis() / 1000L;
        final ConcurrentMap<Long, CacheNotificationResponseHeader> notificationResponseHeaderCache = this.tenantNotificationResponseHeaderCache
                .computeIfAbsent(tenantId, id -> new ConcurrentHashMap<>());
        final CacheNotificationResponseHeader cached = notificationResponseHeaderCache.get(appUserId);
        if (cached != null && (now - cached.getLastFetch()) <= 1) {
            return cached.hasNotifications();
        }
        final boolean hasNotifications = checkForUnreadNotifications(appUserId);
        notificationResponseHeaderCache.put(appUserId, new CacheNotificationResponseHeader(hasNotifications, now));
        return hasNotifications;
    }

    private boolean checkForUnreadNotifications(Long appUserId) {
        return this.notificationMapperRepository.hasUnreadNotifications(appUserId);
    }

    @Override
    public void updateNotificationReadStatus() {
        final Long appUserId = context.authenticatedUser().getId();
        this.notificationMapperRepository.markUnreadNotificationsAsRead(appUserId);
    }

    @Override
    public Page<NotificationData> getAllUnreadNotifications(final SearchParameters searchParameters) {
        final Long appUserId = context.authenticatedUser().getId();
        final Pageable pageable = toPageable(searchParameters);
        final org.springframework.data.domain.Page<NotificationData> springPage = this.notificationMapperRepository
                .findUnreadNotificationDataByUserId(appUserId, pageable);
        return toFineractPage(springPage);
    }

    @Override
    public Page<NotificationData> getAllNotifications(final SearchParameters searchParameters) {
        final Long appUserId = context.authenticatedUser().getId();
        final Pageable pageable = toPageable(searchParameters);
        // Use the new method that doesn't filter by isRead, avoiding the NULL parameter type issue
        final org.springframework.data.domain.Page<NotificationData> springPage = this.notificationMapperRepository
                .findNotificationDataByUserId(appUserId, pageable);
        return toFineractPage(springPage);
    }

    private Pageable toPageable(final SearchParameters searchParameters) {
        final int limit = searchParameters.hasLimit() ? searchParameters.getLimit() : SearchParameters.DEFAULT_MAX_LIMIT;
        final int offset = searchParameters.hasOffset() ? searchParameters.getOffset() : 0;

        if (limit <= 0) {
            throw new IllegalArgumentException("Limit must be greater than zero");
        }

        if (offset < 0) {
            throw new IllegalArgumentException("Offset must not be negative");
        }

        final int page = offset / limit;

        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");

        if (searchParameters.hasOrderBy()) {
            final String orderBy = searchParameters.getOrderBy();
            final Sort.Direction direction = "ASC".equalsIgnoreCase(searchParameters.getSortOrder()) ? Sort.Direction.ASC
                    : Sort.Direction.DESC;
            sort = Sort.by(direction, orderBy);
        }

        return PageRequest.of(page, limit, sort);
    }

    private Page<NotificationData> toFineractPage(final org.springframework.data.domain.Page<NotificationData> springPage) {
        return new Page<>(springPage.getContent(), Math.toIntExact(springPage.getTotalElements()));
    }
}
