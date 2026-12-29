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
package org.apache.fineract.cob.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.cob.COBBusinessStep;
import org.apache.fineract.cob.data.BusinessStep;
import org.apache.fineract.cob.domain.BatchBusinessStep;
import org.apache.fineract.cob.domain.BatchBusinessStepRepository;
import org.apache.fineract.cob.exceptions.BusinessStepException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;

class ConfigJobParameterServiceImplTest {

    private static final String JOB_NAME = "LOAN_CLOSE_OF_BUSINESS";

    private final BatchBusinessStepRepository batchBusinessStepRepository = mock(BatchBusinessStepRepository.class);
    private final BusinessStepConfigDataParser dataParser = mock(BusinessStepConfigDataParser.class);
    private final BusinessStepCategoryService categoryService = mock(BusinessStepCategoryService.class);
    private final ApplicationContext applicationContext = mock(ApplicationContext.class);
    private final JsonCommand command = mock(JsonCommand.class);
    private final ConfigJobParameterServiceImpl underTest = new ConfigJobParameterServiceImpl(batchBusinessStepRepository, dataParser,
            List.of(categoryService), applicationContext, mock(BusinessStepMapper.class));

    @BeforeEach
    void setUp() {
        when(categoryService.getCobJobName()).thenReturn(JOB_NAME);
        when(categoryService.getBusinessStepClass()).thenAnswer(invocation -> TestBusinessStep.class);
        when(applicationContext.getBeanNamesForType(TestBusinessStep.class)).thenReturn(new String[] { "applyCharge" });
        TestBusinessStep applyCharge = mock(TestBusinessStep.class);
        when(applyCharge.getEnumStyledName()).thenReturn("APPLY_CHARGE");
        when(applicationContext.getBean("applyCharge")).thenReturn(applyCharge);
    }

    @Test
    void keepsAConfiguredStepThatHasNoBean() {
        when(batchBusinessStepRepository.findAllByJobName(JOB_NAME))
                .thenReturn(List.of(config("APPLY_CHARGE", 1L), config("EXTERNAL_ASSET_OWNER_TRANSFER", 2L)));
        when(dataParser.parseUpdate(command)).thenReturn(List.of(step("EXTERNAL_ASSET_OWNER_TRANSFER", 1L), step("APPLY_CHARGE", 2L)));

        underTest.updateStepConfigByJobName(command, JOB_NAME);

        ArgumentCaptor<BatchBusinessStep> saved = ArgumentCaptor.forClass(BatchBusinessStep.class);
        verify(batchBusinessStepRepository).deleteAllByJobName(JOB_NAME);
        verify(batchBusinessStepRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(BatchBusinessStep::getStepName, BatchBusinessStep::getStepOrder)
                .containsExactly(tuple("EXTERNAL_ASSET_OWNER_TRANSFER", 1L),
                        tuple("APPLY_CHARGE", 2L));
    }

    @Test
    void rejectsANewStepThatHasNoBean() {
        when(batchBusinessStepRepository.findAllByJobName(JOB_NAME)).thenReturn(List.of(config("APPLY_CHARGE", 1L)));
        when(dataParser.parseUpdate(command)).thenReturn(List.of(step("APPLY_CHARGE", 1L), step("EXTERNAL_ASSET_OWNER_TRANSFER", 2L)));

        assertThatThrownBy(() -> underTest.updateStepConfigByJobName(command, JOB_NAME)).isInstanceOf(BusinessStepException.class)
                .hasMessage("[EXTERNAL_ASSET_OWNER_TRANSFER] Business steps are not configurable for this job.");
        verify(batchBusinessStepRepository, never()).deleteAllByJobName(any());
    }

    @Test
    void rejectsDuplicateOrderValues() {
        when(dataParser.parseUpdate(command)).thenReturn(List.of(step("APPLY_CHARGE", 1L), step("LOAN_CLOSE", 1L)));

        assertThatThrownBy(() -> underTest.updateStepConfigByJobName(command, JOB_NAME)).isInstanceOf(BusinessStepException.class)
                .hasMessage("Business steps must not have duplicate order values.");
        verify(batchBusinessStepRepository, never()).deleteAllByJobName(any());
    }

    @Test
    void rejectsNullZeroAndNegativeOrders() {
        for (final Long invalidOrder : new Long[] { null, 0L, -1L }) {
            when(dataParser.parseUpdate(command)).thenReturn(List.of(step("APPLY_CHARGE", invalidOrder)));

            assertThatThrownBy(() -> underTest.updateStepConfigByJobName(command, JOB_NAME)).isInstanceOf(BusinessStepException.class)
                    .hasMessage("Business step order must be a positive number.");
        }
        verify(batchBusinessStepRepository, never()).deleteAllByJobName(any());
    }

    @Test
    void rejectsBlankStepName() {
        when(dataParser.parseUpdate(command)).thenReturn(List.of(step("  ", 1L)));

        assertThatThrownBy(() -> underTest.updateStepConfigByJobName(command, JOB_NAME)).isInstanceOf(BusinessStepException.class)
                .hasMessage("Business step name must not be blank.");
        verify(batchBusinessStepRepository, never()).deleteAllByJobName(any());
    }

    @Test
    void rejectsDuplicateStepNames() {
        when(dataParser.parseUpdate(command)).thenReturn(List.of(step("APPLY_CHARGE", 1L), step("APPLY_CHARGE", 2L)));

        assertThatThrownBy(() -> underTest.updateStepConfigByJobName(command, JOB_NAME)).isInstanceOf(BusinessStepException.class)
                .hasMessage("Business steps must not contain duplicate step names.");
        verify(batchBusinessStepRepository, never()).deleteAllByJobName(any());
    }

    private static BusinessStep step(String stepName, Long order) {
        BusinessStep step = new BusinessStep();
        step.setStepName(stepName);
        step.setOrder(order);
        return step;
    }

    private static BatchBusinessStep config(String stepName, Long order) {
        BatchBusinessStep step = new BatchBusinessStep();
        step.setJobName(JOB_NAME);
        step.setStepName(stepName);
        step.setStepOrder(order);
        return step;
    }

    private interface TestBusinessStep extends COBBusinessStep<AbstractPersistableCustom<Long>> {}
}
