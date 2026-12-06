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
package org.apache.fineract.infrastructure.businessdate.service;

import io.github.resilience4j.retry.annotation.Retry;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.businessdate.data.service.BusinessDateDTO;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDate;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateRepository;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.businessdate.exception.BusinessDateNotFoundException;
import org.apache.fineract.infrastructure.businessdate.mapper.BusinessDateMapper;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BusinessDateReadPlatformServiceImpl implements BusinessDateReadPlatformService {

    private final BusinessDateRepository repository;
    private final BusinessDateMapper businessDateMapper;
    private final ConfigurationDomainService configurationDomainService;

    @Override
    public List<BusinessDateDTO> findAll() {
        List<BusinessDate> businessDateList = repository.findAllBusinessDates();
        return businessDateMapper.mapEntity(businessDateList);
    }

    @Override
    public BusinessDateDTO findByType(String type) {
        BusinessDateType businessDateType;
        try {
            businessDateType = BusinessDateType.valueOf(type);
        } catch (IllegalArgumentException e) {
            log.error("Provided business date type cannot be found: {}", type);
            throw BusinessDateNotFoundException.notExist(type, e);
        }
        Optional<BusinessDate> businessDate = repository.findByType(businessDateType);
        if (businessDate.isEmpty()) {
            log.error("Business date with the provided type cannot be found {}", type);
            throw BusinessDateNotFoundException.notFound(type);
        }
        return businessDateMapper.mapEntity(businessDate.get());
    }

    @Override
    @Retry(name = "tenantContextLookup")
    public Map<BusinessDateType, LocalDate> getBusinessDates() {
        Map<BusinessDateType, LocalDate> businessDateMap = new HashMap<>();
        LocalDate tenantDate = DateUtils.getLocalDateOfTenant();
        businessDateMap.put(BusinessDateType.BUSINESS_DATE, tenantDate);
        businessDateMap.put(BusinessDateType.COB_DATE, tenantDate);
        if (configurationDomainService.isBusinessDateEnabled()) {
            final List<BusinessDateDTO> businessDateResponseList = this.findAll();
            for (BusinessDateDTO businessDateResponse : businessDateResponseList) {
                businessDateMap.put(businessDateResponse.getType(), businessDateResponse.getDate());
            }
        }
        return businessDateMap;
    }
}
