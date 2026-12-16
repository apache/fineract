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

package org.apache.fineract.portfolio.interestratechart.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

import jakarta.ws.rs.core.Response;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exceptionmapper.PlatformApiDataValidationExceptionMapper;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartReadServiceImpl.InterestRateChartExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class InterestRateChartReadServiceImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private InterestRateChartExtractor chartExtractor;
    @Mock
    private InterestRateChartDropdownReadService chartDropdownReadPlatformService;
    @Mock
    private InterestIncentiveDropdownReadService interestIncentiveDropdownReadService;
    @Mock
    private CodeValueReadPlatformService codeValueReadPlatformService;
    @InjectMocks
    private InterestRateChartReadServiceImpl service;

    @Test
    void retrieveAllRejectsMissingProductIdBeforeQueryingDatabase() {
        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> service.retrieveAllWithSlabs(null));

        assertEquals(1, exception.getErrors().size());
        assertEquals("productId", exception.getErrors().getFirst().getParameterName());
        assertEquals("validation.msg.interestchart.productId.cannot.be.blank",
                exception.getErrors().getFirst().getUserMessageGlobalisationCode());
        try (Response response = new PlatformApiDataValidationExceptionMapper().toResponse(exception)) {
            assertEquals(400, response.getStatus());
        }
        verifyNoInteractions(jdbcTemplate, chartExtractor);
    }

}
