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

package org.apache.fineract.portfolio.rate.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableCustom;
import org.apache.fineract.portfolio.charge.exception.ChargeParameterUpdateNotSupportedException;
import org.apache.fineract.useradministration.domain.AppUser;

/**
 * Bowpi GT Created by Jose on 19/07/2017.
 */

@Entity
@Table(name = "m_rate", uniqueConstraints = { @UniqueConstraint(columnNames = { "name" }, name = "name") })
public class Rate extends AbstractAuditableCustom {

    @Column(name = "name", length = 250, unique = true)
    private String name;

    @Column(name = "percentage", scale = 10, precision = 2, nullable = false)
    private BigDecimal percentage;

    @Column(name = "product_apply", length = 100)
    private Integer productApply;

    @Column(name = "active", nullable = false)
    private boolean active;

    @ManyToOne
    @JoinColumn(name = "approve_user", nullable = true)
    private AppUser approveUser;

    public Rate() {}

    public Rate(String name, BigDecimal percentage, RateAppliesTo productApply, boolean active, AppUser approveUser) {
        this.name = name;
        this.percentage = percentage;
        this.productApply = productApply.getValue();
        this.active = active;
        this.approveUser = approveUser;
    }

    public Rate(String name, BigDecimal percentage, RateAppliesTo productApply, boolean active) {
        this.name = name;
        this.percentage = percentage;
        this.productApply = productApply.getValue();
        this.active = active;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public void setPercentage(BigDecimal percentage) {
        this.percentage = percentage;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public AppUser getApproveUser() {
        return approveUser;
    }

    public void setApproveUser(AppUser approveUser) {
        this.approveUser = approveUser;
    }

    public Integer getProductApply() {
        return productApply;
    }

    public void setProductApply(Integer productApply) {
        this.productApply = productApply;
    }

    @Override
    public String toString() {
        return "Rate{" + "name='" + name + '\'' + ", percentage=" + percentage + ", productApply='" + productApply + '\'' + ", active="
                + active + ", approveUser=" + approveUser + '}';
    }

    public static Rate from(String name, BigDecimal percentage, RateAppliesTo productApply, Boolean active) {
        return new Rate(name, percentage, productApply, active);
    }

    public static Rate createNew(final String name, final BigDecimal percentage, final RateAppliesTo productApply, final boolean active,
            final AppUser approveUser) {
        return new Rate(name, percentage, productApply, active, approveUser);
    }

    public void updateName(final String newName) {
        this.name = StringUtils.defaultIfEmpty(newName, null);
    }

    public void updatePercentage(final BigDecimal newPercentage) {
        this.percentage = newPercentage;
    }

    public void updateProductApply(final Integer newProductApply) {
        if (!Objects.equals(this.productApply, newProductApply)) {
            final String errorMessage = "Update of Rate applies to is not supported";
            throw new ChargeParameterUpdateNotSupportedException("rate.applies.to", errorMessage);
        }
    }

    public void updateActive(final boolean newActive) {
        this.active = newActive;
    }

    public Long getApproveUserId() {
        Long approveUserId = null;
        if (this.approveUser != null) {
            approveUserId = this.approveUser.getId();
        }
        return approveUserId;
    }

    public void assembleFrom(String name, BigDecimal percentage, Integer productApply, boolean active) {
        this.name = name;
        this.percentage = percentage;
        this.productApply = productApply;
        this.active = active;
    }
}
