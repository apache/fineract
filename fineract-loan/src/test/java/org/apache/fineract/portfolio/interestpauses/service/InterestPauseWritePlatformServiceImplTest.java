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
package org.apache.fineract.portfolio.interestpauses.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.ArrayList;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTermVariations;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleType;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanTermVariationsRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InterestPauseWritePlatformServiceImplTest {

    @Mock
    private LoanTermVariationsRepository loanTermVariationsRepository;
    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private LoanAssembler loanAssembler;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanScheduleService loanScheduleService;
    @Mock
    private PlatformSecurityContext context;

    @InjectMocks
    private InterestPauseWritePlatformServiceImpl underTest;

    @ParameterizedTest
    @CsvSource({ "fr_FR, 15 mars 2026, 20 mars 2026", "fr-FR, 15 mars 2026, 20 mars 2026", "de_DE, 15 März 2026, 20 März 2026",
            "de-DE, 15 März 2026, 20 März 2026", "es_ES, 15 marzo 2026, 20 marzo 2026", "es-ES, 15 marzo 2026, 20 marzo 2026" })
    void createInterestPauseParsesUnderscoreAndHyphenRegionalLocales(final String localeTag, final String startDate, final String endDate) {
        Loan loan = mock(Loan.class);
        Office office = mock(Office.class);
        LoanProductRelatedDetail scheduleDetail = mock(LoanProductRelatedDetail.class);
        given(office.getHierarchy()).willReturn(".");
        given(loan.getOffice()).willReturn(office);
        given(loan.getStatus()).willReturn(LoanStatus.ACTIVE);
        given(loan.getLoanStatus()).willReturn(LoanStatus.ACTIVE);
        given(loan.getSubmittedOnDate()).willReturn(LocalDate.of(2026, 1, 1));
        given(loan.getMaturityDate()).willReturn(LocalDate.of(2026, 12, 31));
        given(loan.getLoanRepaymentScheduleDetail()).willReturn(scheduleDetail);
        given(scheduleDetail.getLoanScheduleType()).willReturn(LoanScheduleType.PROGRESSIVE);
        given(loan.isInterestBearing()).willReturn(true);
        given(scheduleDetail.isInterestRecalculationEnabled()).willReturn(true);
        given(loan.getLoanTermVariations()).willReturn(new ArrayList<>());
        given(loanAssembler.assembleFrom(1L, false)).willReturn(loan);
        given(loanTermVariationsRepository.saveAndFlush(any(LoanTermVariations.class))).willAnswer(invocation -> invocation.getArgument(0));

        underTest.createInterestPause(1L, startDate, endDate, "dd MMMM yyyy", localeTag);

        ArgumentCaptor<LoanTermVariations> captor = ArgumentCaptor.forClass(LoanTermVariations.class);
        verify(loanTermVariationsRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getTermApplicableFrom()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(captor.getValue().getDateValue()).isEqualTo(LocalDate.of(2026, 3, 20));
    }
}
