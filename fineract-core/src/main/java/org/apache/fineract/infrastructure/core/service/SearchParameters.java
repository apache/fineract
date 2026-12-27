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

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.OffsetValidator;
import org.apache.fineract.infrastructure.security.utils.SqlIdentifierValidator;

@Getter
public final class SearchParameters {

    /**
     * The number of rows that a list API returns when the request has no limit.
     */
    public static final int DEFAULT_PAGE_LIMIT = 10;

    /**
     * The maximum number of rows that a list API returns in one page.
     */
    public static final int MAX_PAGE_LIMIT = 100;

    private Long officeId;
    private String externalId;
    private String name;
    private String hierarchy;
    private String firstname;
    private String lastname;
    private String status;
    private Integer offset;
    @Getter(AccessLevel.NONE)
    private Integer limit;
    @Getter(AccessLevel.NONE)
    private String orderBy;
    @Getter(AccessLevel.NONE)
    private String sortOrder;
    private String accountNo;
    private String currencyCode;
    private Long staffId;
    private Long loanId;
    private Long clientId;
    private Long savingsId;
    @Getter(AccessLevel.NONE)
    private Boolean orphansOnly;
    private Long provisioningEntryId;
    private Long productId;
    private Long categoryId;
    private Integer legalForm;

    @Builder
    private SearchParameters(final Long officeId, final String externalId, final String name, final String hierarchy,
            final String firstname, final String lastname, final String status, final Integer offset, final Integer limit,
            final String orderBy, final String sortOrder, final String accountNo, final String currencyCode, final Long staffId,
            final Long loanId, final Long clientId, final Long savingsId, final Boolean orphansOnly, final Long provisioningEntryId,
            final Long productId, final Long categoryId, final Integer legalForm) {
        OffsetValidator.validate(offset);
        this.officeId = officeId;
        this.externalId = externalId;
        this.name = name;
        this.hierarchy = hierarchy;
        this.firstname = firstname;
        this.lastname = lastname;
        this.status = status;
        this.offset = offset;
        this.limit = limit;
        this.orderBy = orderBy;
        this.sortOrder = sortOrder;
        this.accountNo = accountNo;
        this.currencyCode = currencyCode;
        this.staffId = staffId;
        this.loanId = loanId;
        this.clientId = clientId;
        this.savingsId = savingsId;
        this.orphansOnly = orphansOnly;
        this.provisioningEntryId = provisioningEntryId;
        this.productId = productId;
        this.categoryId = categoryId;
        this.legalForm = legalForm;
    }

    /**
     * The orderBy is concatenated into SQL by many read services, so only plain column identifiers are returned.
     */
    public String getOrderBy() {
        return SqlIdentifierValidator.validateOrderBy(orderBy);
    }

    /**
     * The sortOrder is concatenated into SQL by many read services, so only ASC or DESC is returned.
     */
    public String getSortOrder() {
        return SqlIdentifierValidator.validateSortOrder(sortOrder);
    }

    /**
     * Gives the page limit of a list API request.
     * <ul>
     * <li>If the request has no limit, this method gives {@link #DEFAULT_PAGE_LIMIT}.</li>
     * <li>If the limit is more than {@link #MAX_PAGE_LIMIT}, this method gives {@link #MAX_PAGE_LIMIT}.</li>
     * <li>If the limit is 0 or less, this method gives {@link #MAX_PAGE_LIMIT}. Thus a request cannot get all the rows
     * in one page.</li>
     * </ul>
     * Use this method only in the API layer. Internal callers of the read services must get all the rows when they set
     * no limit.
     *
     * @param limit
     *            the limit of the request, or null
     * @return the limit to use, from 1 to {@link #MAX_PAGE_LIMIT}
     */
    public static int pageLimit(final Integer limit) {
        if (limit == null) {
            return DEFAULT_PAGE_LIMIT;
        }
        if (limit <= 0 || limit > MAX_PAGE_LIMIT) {
            return MAX_PAGE_LIMIT;
        }
        return limit;
    }

    public Integer getLimit() {
        if (limit == null) {
            return DEFAULT_PAGE_LIMIT;
        }

        if (limit > 0) {
            return limit;
        }

        return null; // unlimited (0 or less)
    }

    public Boolean getOrphansOnly() {
        return Boolean.TRUE.equals(orphansOnly);
    }

    public boolean hasOrderBy() {
        return StringUtils.isNotBlank(this.orderBy);
    }

    public boolean hasSortOrder() {
        return StringUtils.isNotBlank(this.sortOrder);
    }

    public boolean hasOfficeId() {
        return this.officeId != null && this.officeId != 0;
    }

    public boolean hasCurrencyCode() {
        return StringUtils.isNotBlank(this.currencyCode);
    }

    public boolean hasLimit() {
        return this.limit != null && this.limit > 0;
    }

    public boolean hasOffset() {
        return this.offset != null;
    }

    public boolean hasHierarchy() {
        return StringUtils.isNotBlank(this.hierarchy);
    }

    public boolean hasStaffId() {
        return this.staffId != null && this.staffId != 0;
    }

    public boolean hasLoanId() {
        return this.loanId != null && this.loanId != 0;
    }

    public boolean hasSavingsId() {
        return this.savingsId != null && this.savingsId != 0;
    }

    public boolean hasProvisioningEntryId() {
        return this.provisioningEntryId != null && this.provisioningEntryId != 0;
    }

    public boolean hasProductId() {
        return this.productId != null && this.productId != 0;
    }

    public boolean hasCategoryId() {
        return this.categoryId != null && this.categoryId != 0;
    }

    public boolean isPerson() {
        return this.legalForm != null && this.legalForm == 1;
    }

    public boolean isEntity() {
        return this.legalForm != null && this.legalForm == 2;
    }

    public boolean hasLegalForm() {
        return this.legalForm != null;
    }
}
