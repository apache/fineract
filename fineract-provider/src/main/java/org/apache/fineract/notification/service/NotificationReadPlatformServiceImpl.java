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

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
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

    private static final Set<String> SORTABLE_ATTRIBUTES = Set.of("id", "createdAt", "isRead");

    /**
     * How long one user's answer is reused. The basic-auth filter asks on every request, so a short window still means
     * one query per user per window; 30 seconds keeps the header fresh enough for a polling client while the user's own
     * mark-read clears it at once (see {@link #updateNotificationReadStatus()}).
     */
    static final long UNREAD_CHECK_CACHE_SECONDS = 30L;

    /**
     * How long an entry is kept after its last write before a sweep may drop it. An entry also carries the user's
     * invalidation generation, so it has to outlast any check that is still running: dropping it earlier would reset
     * that generation and let a check whose query started before a mark-read put its stale answer back. Ten minutes is
     * far longer than a request lives, and it is what bounds the cache to the users seen within that window.
     */
    static final long ENTRY_RETENTION_SECONDS = 600L;

    /** How often the sweep may run, so a large cache costs one pass a minute rather than one pass a request. */
    static final long SWEEP_INTERVAL_SECONDS = 60L;

    // Shared by every request thread (the basic-auth filter calls hasUnreadNotifications on each request), so the map
    // is concurrent: concurrent puts into a plain HashMap can corrupt it. One entry per user, swept once it has gone
    // ENTRY_RETENTION_SECONDS without a write, so the map holds the users seen in that window rather than every user
    // who has ever authenticated.
    private final ConcurrentMap<UserKey, CachedUnreadCheck> unreadCheckCache = new ConcurrentHashMap<>();
    private final AtomicLong lastSweepAtSeconds = new AtomicLong();

    private final PlatformSecurityContext context;
    private final NotificationMapperRepository notificationMapperRepository;

    private record UserKey(Long tenantId, Long appUserId) {
    }

    /**
     * What is remembered for one user: the answer, when it was written, and the user's invalidation generation. A
     * mark-read leaves an entry whose {@code answer} is {@code null}, which carries the bumped generation without
     * answering anything, so the next check asks the database again.
     */
    private record CachedUnreadCheck(Boolean answer, long writtenAtSeconds, long generation) {

        private boolean isFresh(final long nowSeconds) {
            return answer != null && nowSeconds - writtenAtSeconds < UNREAD_CHECK_CACHE_SECONDS;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasUnreadNotifications(Long appUserId) {
        final long now = nowSeconds();
        sweepStaleEntries(now);
        final UserKey key = new UserKey(ThreadLocalContextUtil.getTenant().getId(), appUserId);
        final CachedUnreadCheck cached = unreadCheckCache.get(key);
        if (cached != null && cached.isFresh(now)) {
            return Boolean.TRUE.equals(cached.answer());
        }
        final long generation = cached == null ? 0L : cached.generation();
        final boolean hasNotifications = checkForUnreadNotifications(appUserId);
        // Keep the answer only while the generation its query started in is still the user's: a mark-read in between
        // bumped the generation, which means this answer is already stale.
        unreadCheckCache.compute(key, (ignored, current) -> {
            final long currentGeneration = current == null ? 0L : current.generation();
            if (currentGeneration != generation) {
                return current;
            }
            return new CachedUnreadCheck(hasNotifications, now, currentGeneration);
        });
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
        final long now = nowSeconds();
        // Drop the answer but keep the user's generation, bumped, so a check that is still running cannot put its
        // stale answer back. What is left behind is swept like any other entry once it stops being written to.
        unreadCheckCache.compute(key,
                (ignored, current) -> new CachedUnreadCheck(null, now, (current == null ? 0L : current.generation()) + 1L));
    }

    /** The wall clock the cache ages its entries against. Overridden in the tests to drive the sweep. */
    long nowSeconds() {
        return System.currentTimeMillis() / 1000L;
    }

    /** Visible for tests: how many users the cache is currently holding. */
    int cachedEntryCount() {
        return unreadCheckCache.size();
    }

    /**
     * Drops entries that have gone {@link #ENTRY_RETENTION_SECONDS} without a write, at most once every
     * {@link #SWEEP_INTERVAL_SECONDS}, on whichever request thread gets there first.
     */
    private void sweepStaleEntries(final long nowSeconds) {
        final long lastSweep = lastSweepAtSeconds.get();
        if (nowSeconds - lastSweep < SWEEP_INTERVAL_SECONDS) {
            return;
        }
        if (!lastSweepAtSeconds.compareAndSet(lastSweep, nowSeconds)) {
            return;
        }
        unreadCheckCache.values().removeIf(entry -> nowSeconds - entry.writtenAtSeconds() >= ENTRY_RETENTION_SECONDS);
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
            if (!SORTABLE_ATTRIBUTES.contains(orderBy)) {
                throw new InputValidationException("orderBy column '" + orderBy + "' is not supported");
            }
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
