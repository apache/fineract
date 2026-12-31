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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.apache.fineract.portfolio.interestratechart.data.InterestRateChartCreateRequest;
import org.apache.fineract.portfolio.interestratechart.domain.InterestRateChart;
import org.apache.fineract.portfolio.interestratechart.domain.InterestRateChartRepositoryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InterestRateChartWriteServiceImplTest {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final LocalDate EXPECTED_DATE = LocalDate.of(2026, 3, 15);

    @Mock
    private InterestRateChartRepositoryWrapper interestRateChartRepository;

    @InjectMocks
    private InterestRateChartWriteServiceImpl underTest;

    @ParameterizedTest
    @CsvSource({ "fr_FR, 15 mars 2026", "fr-FR, 15 mars 2026", "de_DE, 15 März 2026", "de-DE, 15 März 2026", "es_ES, 15 marzo 2026",
            "es-ES, 15 marzo 2026" })
    void createInterestRateChartParsesRegionalLocaleTags(final String localeTag, final String fromDate) {
        InterestRateChartCreateRequest request = InterestRateChartCreateRequest.builder().name("Chart").description("Test chart")
                .dateFormat(DATE_FORMAT).locale(localeTag).fromDate(fromDate).build();

        underTest.createInterestRateChart(request);

        ArgumentCaptor<InterestRateChart> captor = ArgumentCaptor.forClass(InterestRateChart.class);
        verify(interestRateChartRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getFromDate()).isEqualTo(EXPECTED_DATE);
    }

    @Test
    void createInterestRateChartFallsBackToDefaultLocaleWhenLocaleIsNull() {
        String formattedDate = DateTimeFormatter.ofPattern(DATE_FORMAT, Locale.getDefault()).format(EXPECTED_DATE);
        InterestRateChartCreateRequest request = InterestRateChartCreateRequest.builder().name("Chart").description("Test chart")
                .dateFormat(DATE_FORMAT).locale(null).fromDate(formattedDate).build();

        underTest.createInterestRateChart(request);

        ArgumentCaptor<InterestRateChart> captor = ArgumentCaptor.forClass(InterestRateChart.class);
        verify(interestRateChartRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getFromDate()).isEqualTo(EXPECTED_DATE);
    }
}
