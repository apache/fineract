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
package org.apache.fineract.infrastructure.core.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.cache.service.ThreadLocalCacheStore;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.springframework.cache.Cache;
import org.springframework.util.Assert;

/**
 * A utility class for managing ThreadLocal context in the application. Provides methods for context initialization and
 * cleanup.
 */
public final class ThreadLocalContextUtil {

    public static final String CONTEXT_TENANTS = "tenants";
    private static final ThreadLocal<String> contextHolder = new ThreadLocal<>();
    private static final ThreadLocal<FineractPlatformTenant> tenantContext = new ThreadLocal<>();
    private static final ThreadLocal<String> authTokenContext = new ThreadLocal<>();
    private static final ThreadLocal<Map<BusinessDateType, LocalDate>> businessDateContext = new ThreadLocal<>();
    private static final ThreadLocal<ActionContext> actionContext = new ThreadLocal<>();

    private ThreadLocalContextUtil() {}

    public static FineractPlatformTenant getTenant() {
        return tenantContext.get();
    }

    public static void setTenant(final FineractPlatformTenant tenant) {
        tenantContext.set(tenant);
    }

    public static void clearTenant() {
        tenantContext.remove();
    }

    public static String getDataSourceContext() {
        return contextHolder.get();
    }

    public static void setDataSourceContext(final String dataSourceContext) {
        contextHolder.set(dataSourceContext);
    }

    public static void clearDataSourceContext() {
        contextHolder.remove();
    }

    public static String getAuthToken() {
        return authTokenContext.get();
    }

    public static void setAuthToken(final String authToken) {
        authTokenContext.set(authToken);
    }

    // Map is not serializable, but Hashmap is
    public static Map<BusinessDateType, LocalDate> getBusinessDates() {
        Assert.notNull(businessDateContext.get(), "Business dates cannot be null!");
        return businessDateContext.get();
    }

    public static void setBusinessDates(Map<BusinessDateType, LocalDate> dates) {
        Assert.notNull(dates, "Business dates cannot be null!");
        businessDateContext.set(dates);
    }

    public static LocalDate getBusinessDateByType(BusinessDateType businessDateType) {
        Assert.notNull(businessDateType, "Business date type cannot be null!");
        LocalDate localDate = getBusinessDates().get(businessDateType);
        Assert.notNull(localDate, String.format("Business date with type `%s` is not initialised!", businessDateType));
        return localDate;
    }

    public static LocalDate getBusinessDate() {
        BusinessDateType businessDateType = getActionContext().getBusinessDateType();
        return getBusinessDateByType(businessDateType);
    }

    public static ActionContext getActionContext() {
        return actionContext.get() == null ? ActionContext.DEFAULT : actionContext.get();
    }

    public static void setActionContext(ActionContext context) {
        Assert.notNull(context, "context cannot be null");
        actionContext.set(context);
    }

    public static FineractContext getContext() {
        Map<BusinessDateType, LocalDate> businessDates = getBusinessDates();
        HashMap<BusinessDateType, LocalDate> dates = businessDates instanceof HashMap ? (HashMap<BusinessDateType, LocalDate>) businessDates
                : new HashMap<>(businessDates);
        return new FineractContext(getDataSourceContext(), getTenant(), getAuthToken(), dates, getActionContext());
    }

    public static void init(final FineractContext fineractContext) {
        Assert.notNull(fineractContext, "FineractContext cannot be null during synchronisation!");
        setDataSourceContext(fineractContext.getContextHolder());
        setTenant(fineractContext.getTenantContext());
        setAuthToken(fineractContext.getAuthTokenContext());
        setBusinessDates(fineractContext.getBusinessDateContext());
        setActionContext(fineractContext.getActionContext());
    }

    public static void reset() {
        contextHolder.remove();
        tenantContext.remove();
        authTokenContext.remove();
        businessDateContext.remove();
        actionContext.remove();
        // Transaction-scoped cache entries must not survive from one request (or job execution) to the next.
        ThreadLocalCacheStore.remove();
    }

    public static Runnable preservingContext(final Runnable task) {
        return () -> {
            final String dataSource = contextHolder.get();
            final FineractPlatformTenant tenant = tenantContext.get();
            final String authToken = authTokenContext.get();
            final Map<BusinessDateType, LocalDate> businessDates = businessDateContext.get();
            final ActionContext action = actionContext.get();
            final Map<String, Cache> caches = ThreadLocalCacheStore.detach();
            try {
                task.run();
            } finally {
                ThreadLocalCacheStore.attach(caches);
                restore(contextHolder, dataSource);
                restore(tenantContext, tenant);
                restore(authTokenContext, authToken);
                restore(businessDateContext, businessDates);
                restore(actionContext, action);
            }
        };
    }

    private static <T> void restore(final ThreadLocal<T> local, final T value) {
        if (value == null) {
            local.remove();
        } else {
            local.set(value);
        }
    }

}
