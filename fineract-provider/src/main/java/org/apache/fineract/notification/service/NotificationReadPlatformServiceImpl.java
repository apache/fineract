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
import org.apache.fineract.notification.data.NotificationData;
import org.apache.fineract.notification.domain.NotificationMapperRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
public class NotificationReadPlatformServiceImpl implements NotificationReadPlatformService {

    /**
     * How long one user's answer is reused. The basic-auth filter asks on every request, so a short window still means
     * one query per user per window; 30 seconds keeps the header fresh enough for a polling client while the user's own
     * mark-read clears it at once (see {@link #updateNotificationReadStatus()}).
     */
    static final long UNREAD_CHECK_CACHE_SECONDS = 30L;

    // Shared by every request thread (the basic-auth filter calls hasUnreadNotifications on each request), so both
    // maps are concurrent: concurrent puts into a plain HashMap can corrupt it.
    protected final ConcurrentMap<UserKey, CachedUnreadCheck> unreadCheckCache = new ConcurrentHashMap<>();
    // Per user, bumped by every mark-read (at once and again after its commit). An answer is cached with the generation
    // its query started in and served only while that is still the user's generation, so a poll that queried before the
    // mark-read committed can never put a stale "unread" back, whatever order its put lands in.
    protected final ConcurrentMap<UserKey, Long> unreadCheckGenerations = new ConcurrentHashMap<>();

    protected final PlatformSecurityContext context;
    protected final NotificationMapperRepository notificationMapperRepository;

    private record UserKey(Long tenantId, Long appUserId) {
    }

    private record CachedUnreadCheck(boolean hasNotifications, long fetchedAtSeconds, long generation) {
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasUnreadNotifications(Long appUserId) {
        final UserKey key = new UserKey(ThreadLocalContextUtil.getTenant().getId(), appUserId);
        final long now = System.currentTimeMillis() / 1000L;
        final long generation = unreadCheckGenerations.getOrDefault(key, 0L);
        final CachedUnreadCheck cached = unreadCheckCache.get(key);
        if (cached != null && cached.generation() == generation && (now - cached.fetchedAtSeconds()) < UNREAD_CHECK_CACHE_SECONDS) {
            return cached.hasNotifications();
        }
        final boolean hasNotifications = checkForUnreadNotifications(appUserId);
        unreadCheckCache.put(key, new CachedUnreadCheck(hasNotifications, now, generation));
        return hasNotifications;
    }

    private boolean checkForUnreadNotifications(Long appUserId) {
        return this.notificationMapperRepository.hasUnreadNotifications(appUserId);
    }

    @Override
    public void updateNotificationReadStatus() {
        final Long appUserId = context.authenticatedUser().getId();
        this.notificationMapperRepository.markUnreadNotificationsAsRead(appUserId);
        // The user has just read everything: the next request asks the database again.
        final UserKey key = new UserKey(ThreadLocalContextUtil.getTenant().getId(), appUserId);
        invalidateUnreadCheck(key);
        // If a surrounding transaction holds the update, a poll in between still sees the unread rows; invalidate again
        // once they are committed.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    invalidateUnreadCheck(key);
                }
            });
        }
    }

    private void invalidateUnreadCheck(final UserKey key) {
        unreadCheckGenerations.merge(key, 1L, Long::sum);
        unreadCheckCache.remove(key);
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
        final int limit = searchParameters.hasLimit() ? searchParameters.getLimit() : SearchParameters.DEFAULT_PAGE_LIMIT;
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
