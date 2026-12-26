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
package org.apache.fineract.infrastructure.configuration.service;

import static org.apache.fineract.query.QCExternalService.cExternalService;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.configuration.data.ExternalServicesData;
import org.apache.fineract.infrastructure.configuration.domain.ExternalServicesDataProjection;
import org.apache.fineract.infrastructure.configuration.exception.ExternalServiceConfigurationNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExternalServicesReadPlatformServiceImpl implements ExternalServicesReadPlatformService {

    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public ExternalServicesData getExternalServiceDetailsByServiceName(final String serviceName) {
        final String serviceNameToUse = switch (serviceName) {
            case "S3" -> ExternalServicesConstants.S3_SERVICE_NAME;
            case "SMTP" -> ExternalServicesConstants.SMTP_SERVICE_NAME;
            case "SMS" -> ExternalServicesConstants.SMS_SERVICE_NAME;
            case "NOTIFICATION" -> ExternalServicesConstants.NOTIFICATION_SERVICE_NAME;
            default -> throw new ExternalServiceConfigurationNotFoundException(serviceName);
        };

        final List<ExternalServicesData> services = queryFactory.select(new ExternalServicesDataProjection()).from(cExternalService)
                .where(cExternalService.name.eq(serviceNameToUse)).fetch();
        return services.isEmpty() ? new ExternalServicesData().setId(0L) : services.getLast();
    }
}
