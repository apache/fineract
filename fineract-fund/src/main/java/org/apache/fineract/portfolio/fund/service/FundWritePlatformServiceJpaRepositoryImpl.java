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
package org.apache.fineract.portfolio.fund.service;

import jakarta.persistence.PersistenceException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.portfolio.fund.data.FundRequest;
import org.apache.fineract.portfolio.fund.data.FundResponse;
import org.apache.fineract.portfolio.fund.domain.Fund;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.exception.FundNotFoundException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
public class FundWritePlatformServiceJpaRepositoryImpl implements FundWritePlatformService {

    private final FundRepository fundRepository;

    @Transactional
    @Override
    @CacheEvict(value = "funds", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('fn')")
    public FundResponse createFund(final FundRequest request) {
        try {
            final Fund fund = Fund.createNew(request.getName(), request.getExternalId());

            this.fundRepository.saveAndFlush(fund);

            return FundResponse.builder().resourceId(fund.getId()).build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleFundDataIntegrityIssues(request, dve.getMostSpecificCause(), dve);
            return null;
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleFundDataIntegrityIssues(request, throwable, dve);
            return null;
        }
    }

    @Transactional
    @Override
    @CacheEvict(value = "funds", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('fn')")
    public FundResponse updateFund(final Long fundId, final FundRequest request) {
        try {
            final Fund fund = this.fundRepository.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId));

            final Map<String, Object> changes = updateFund(fund, request);
            if (!changes.isEmpty()) {
                this.fundRepository.saveAndFlush(fund);
            }

            return FundResponse.builder().resourceId(fund.getId()).changes(changes.isEmpty() ? null : changes).build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleFundDataIntegrityIssues(request, dve.getMostSpecificCause(), dve);
            return null;
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleFundDataIntegrityIssues(request, throwable, dve);
            return null;
        }
    }

    private Map<String, Object> updateFund(final Fund fund, final FundRequest request) {
        final Map<String, Object> actualChanges = new LinkedHashMap<>();

        if (request.getName() != null && !request.getName().equals(fund.getName())) {
            actualChanges.put("name", request.getName());
            fund.updateName(request.getName());
        }

        if (request.getExternalId() != null && !request.getExternalId().equals(fund.getExternalId())) {
            actualChanges.put("externalId", request.getExternalId());
            fund.updateExternalId(request.getExternalId());
        }

        return actualChanges;
    }

    private void handleFundDataIntegrityIssues(final FundRequest request, final Throwable realCause, final Exception dve) {
        if (realCause.getMessage().contains("m_fund_external_id_key")) {
            throw new PlatformDataIntegrityException("error.msg.fund.duplicate.externalId",
                    "A fund with external id '" + request.getExternalId() + "' already exists", "externalId", request.getExternalId());
        } else if (realCause.getMessage().contains("m_fund_external_id_name")) {
            throw new PlatformDataIntegrityException("error.msg.fund.duplicate.name",
                    "A fund with name '" + request.getName() + "' already exists", "name", request.getName());
        }

        log.error("Error occurred.", dve);
        throw ErrorHandler.getMappable(dve, "error.msg.fund.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource: " + realCause.getMessage());
    }
}
