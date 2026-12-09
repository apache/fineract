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
package org.apache.fineract.portfolio.delinquency.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyBucketData;
import org.apache.fineract.portfolio.delinquency.data.DelinquencyRangeData;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketMappingsRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucketType;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRuleRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyRange;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyRangeRepository;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyActionRepository;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyTagHistoryRepository;
import org.apache.fineract.portfolio.delinquency.domain.LoanInstallmentDelinquencyTagRepository;
import org.apache.fineract.portfolio.delinquency.exception.DelinquencyBucketAgesOverlapedException;
import org.apache.fineract.portfolio.delinquency.helper.DelinquencyEffectivePauseHelper;
import org.apache.fineract.portfolio.delinquency.validator.DelinquencyActionParseAndValidator;
import org.apache.fineract.portfolio.delinquency.validator.DelinquencyBucketParseAndValidator;
import org.apache.fineract.portfolio.delinquency.validator.DelinquencyRangeParseAndValidator;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DelinquencyWritePlatformServiceImplTest {

    @Mock
    private DelinquencyBucketParseAndValidator dataValidatorBucket;

    @Mock
    private DelinquencyRangeParseAndValidator dataValidatorRange;

    @Mock
    private DelinquencyRangeRepository repositoryRange;

    @Mock
    private DelinquencyBucketRepository repositoryBucket;

    @Mock
    private DelinquencyBucketMappingsRepository repositoryBucketMappings;

    @Mock
    private LoanDelinquencyTagHistoryRepository loanDelinquencyTagRepository;

    @Mock
    private LoanRepositoryWrapper loanRepository;

    @Mock
    private LoanProductRepository loanProductRepository;

    @Mock
    private LoanDelinquencyDomainService loanDelinquencyDomainService;

    @Mock
    private LoanInstallmentDelinquencyTagRepository loanInstallmentDelinquencyTagRepository;

    @Mock
    private DelinquencyReadPlatformService delinquencyReadPlatformService;

    @Mock
    private LoanDelinquencyActionRepository loanDelinquencyActionRepository;

    @Mock
    private DelinquencyActionParseAndValidator delinquencyActionParseAndValidator;

    @Mock
    private DelinquencyEffectivePauseHelper delinquencyEffectivePauseHelper;

    @Mock
    private BusinessEventNotifierService businessEventNotifierService;

    @Mock
    private DelinquencyWritePlatformServiceHelper delinquencyHelper;

    @Mock
    private DelinquencyMinimumPaymentPeriodAndRuleRepository delinquencyMinimumPaymentPeriodAndRuleRepository;

    private DelinquencyWritePlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DelinquencyWritePlatformServiceImpl(dataValidatorBucket, dataValidatorRange, repositoryRange, repositoryBucket,
                repositoryBucketMappings, loanDelinquencyTagRepository, loanRepository, loanProductRepository, loanDelinquencyDomainService,
                loanInstallmentDelinquencyTagRepository, delinquencyReadPlatformService, loanDelinquencyActionRepository,
                delinquencyActionParseAndValidator, delinquencyEffectivePauseHelper, businessEventNotifierService, delinquencyHelper,
                delinquencyMinimumPaymentPeriodAndRuleRepository, List.of());

        when(delinquencyHelper.sortDelinquencyRangesByMinAge(anyList())).thenAnswer(invocation -> {
            List<DelinquencyRange> ranges = invocation.getArgument(0);
            ranges.sort(Comparator.comparing(DelinquencyRange::getMinimumAgeDays));
            return ranges;
        });
    }

    @Test
    void createDelinquencyBucketWithClosedAndOpenEndedTrailingRangeSucceeds() {
        JsonCommand command = mock(JsonCommand.class);
        DelinquencyBucketData bucketData = bucketData("Bucket A", 1L, 2L);
        DelinquencyRange closedRange = DelinquencyRange.instance("1-30", 1, 30);
        DelinquencyRange openEndedRange = DelinquencyRange.instance("31+", 31, null);

        when(dataValidatorBucket.validateAndParseUpdate(command)).thenReturn(bucketData);
        when(repositoryBucket.findByName("Bucket A")).thenReturn(Optional.empty());
        when(repositoryBucket.saveAndFlush(any(DelinquencyBucket.class))).thenAnswer(invocation -> {
            DelinquencyBucket saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(repositoryRange.findAllById(List.of(1L, 2L))).thenReturn(new ArrayList<>(List.of(closedRange, openEndedRange)));
        when(repositoryBucketMappings.findByDelinquencyBucket(any(DelinquencyBucket.class))).thenReturn(new ArrayList<>());

        CommandProcessingResult result = service.createDelinquencyBucket(command);

        assertThat(result).isNotNull();
        assertThat(result.getResourceId()).isEqualTo(10L);
        verify(repositoryBucketMappings).saveAllAndFlush(anyList());
    }

    @Test
    void updateDelinquencyBucketWithClosedAndOpenEndedTrailingRangeSucceeds() {
        JsonCommand command = mock(JsonCommand.class);
        DelinquencyBucketData bucketData = bucketData("Bucket A", 1L, 2L);
        DelinquencyBucket existingBucket = new DelinquencyBucket("Bucket A");
        existingBucket.setId(10L);
        existingBucket.setBucketType(DelinquencyBucketType.REGULAR);

        DelinquencyRange closedRange = DelinquencyRange.instance("1-30", 1, 30);
        DelinquencyRange openEndedRange = DelinquencyRange.instance("31+", 31, null);

        when(dataValidatorBucket.validateAndParseUpdate(command)).thenReturn(bucketData);
        when(repositoryBucket.getReferenceById(10L)).thenReturn(existingBucket);
        when(delinquencyMinimumPaymentPeriodAndRuleRepository.findByBucketId(10L)).thenReturn(Optional.empty());
        when(repositoryRange.findAllById(List.of(1L, 2L))).thenReturn(new ArrayList<>(List.of(closedRange, openEndedRange)));
        when(repositoryBucketMappings.findByDelinquencyBucket(existingBucket)).thenReturn(new ArrayList<>());

        CommandProcessingResult result = service.updateDelinquencyBucket(10L, command);

        assertThat(result).isNotNull();
        assertThat(result.getResourceId()).isEqualTo(10L);
        verify(repositoryBucketMappings).saveAllAndFlush(anyList());
    }

    @Test
    void updateDelinquencyBucketWithNullBucketTypeAndMultipleRangesSucceeds() {
        JsonCommand command = mock(JsonCommand.class);
        DelinquencyBucketData bucketData = new DelinquencyBucketData(null, "Bucket Null Type",
                List.of(DelinquencyRangeData.reference(1L), DelinquencyRangeData.reference(2L)), null, null);
        DelinquencyBucket existingBucket = new DelinquencyBucket("Bucket Null Type");
        existingBucket.setId(10L);
        existingBucket.setBucketType(null);

        DelinquencyRange firstRange = DelinquencyRange.instance("1-30", 1, 30);
        DelinquencyRange secondRange = DelinquencyRange.instance("31+", 31, null);

        when(dataValidatorBucket.validateAndParseUpdate(command)).thenReturn(bucketData);
        when(repositoryBucket.getReferenceById(10L)).thenReturn(existingBucket);
        when(delinquencyMinimumPaymentPeriodAndRuleRepository.findByBucketId(10L)).thenReturn(Optional.empty());
        when(repositoryRange.findAllById(List.of(1L, 2L))).thenReturn(new ArrayList<>(List.of(firstRange, secondRange)));
        when(repositoryBucketMappings.findByDelinquencyBucket(existingBucket)).thenReturn(new ArrayList<>());

        CommandProcessingResult result = service.updateDelinquencyBucket(10L, command);

        assertThat(result).isNotNull();
        assertThat(result.getResourceId()).isEqualTo(10L);
        assertThat(existingBucket.getBucketType()).isNull();
        verify(repositoryBucketMappings).saveAllAndFlush(anyList());
    }

    @Test
    void createDelinquencyBucketWithOpenEndedRangePrecedingAnotherThrowsOverlapException() {
        JsonCommand command = mock(JsonCommand.class);
        DelinquencyBucketData bucketData = bucketData("Bucket Overlap Open First", 1L, 2L);
        DelinquencyRange openEndedFirst = DelinquencyRange.instance("1+", 1, null);
        DelinquencyRange closedSecond = DelinquencyRange.instance("31-60", 31, 60);

        when(dataValidatorBucket.validateAndParseUpdate(command)).thenReturn(bucketData);
        when(repositoryBucket.findByName("Bucket Overlap Open First")).thenReturn(Optional.empty());
        when(repositoryBucket.saveAndFlush(any(DelinquencyBucket.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(repositoryRange.findAllById(List.of(1L, 2L))).thenReturn(new ArrayList<>(List.of(openEndedFirst, closedSecond)));

        assertThatThrownBy(() -> service.createDelinquencyBucket(command)).isInstanceOf(DelinquencyBucketAgesOverlapedException.class);
    }

    @Test
    void createDelinquencyBucketWithTwoOpenEndedRangesThrowsOverlapException() {
        JsonCommand command = mock(JsonCommand.class);
        DelinquencyBucketData bucketData = bucketData("Bucket Two Open", 1L, 2L);
        DelinquencyRange firstOpenEnded = DelinquencyRange.instance("1+", 1, null);
        DelinquencyRange secondOpenEnded = DelinquencyRange.instance("31+", 31, null);

        when(dataValidatorBucket.validateAndParseUpdate(command)).thenReturn(bucketData);
        when(repositoryBucket.findByName("Bucket Two Open")).thenReturn(Optional.empty());
        when(repositoryBucket.saveAndFlush(any(DelinquencyBucket.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(repositoryRange.findAllById(List.of(1L, 2L))).thenReturn(new ArrayList<>(List.of(firstOpenEnded, secondOpenEnded)));

        assertThatThrownBy(() -> service.createDelinquencyBucket(command)).isInstanceOf(DelinquencyBucketAgesOverlapedException.class);
    }

    @Test
    void createDelinquencyBucketWithOverlappingClosedRangesThrowsOverlapException() {
        JsonCommand command = mock(JsonCommand.class);
        DelinquencyBucketData bucketData = bucketData("Bucket Closed Overlap", 1L, 2L);
        DelinquencyRange firstClosed = DelinquencyRange.instance("1-30", 1, 30);
        DelinquencyRange secondClosed = DelinquencyRange.instance("30-60", 30, 60);

        when(dataValidatorBucket.validateAndParseUpdate(command)).thenReturn(bucketData);
        when(repositoryBucket.findByName("Bucket Closed Overlap")).thenReturn(Optional.empty());
        when(repositoryBucket.saveAndFlush(any(DelinquencyBucket.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(repositoryRange.findAllById(List.of(1L, 2L))).thenReturn(new ArrayList<>(List.of(firstClosed, secondClosed)));

        assertThatThrownBy(() -> service.createDelinquencyBucket(command)).isInstanceOf(DelinquencyBucketAgesOverlapedException.class);
    }

    private static DelinquencyBucketData bucketData(String name, Long firstRangeId, Long secondRangeId) {
        return new DelinquencyBucketData(null, name,
                List.of(DelinquencyRangeData.reference(firstRangeId), DelinquencyRangeData.reference(secondRangeId)),
                DelinquencyBucketType.REGULAR, null);
    }
}
