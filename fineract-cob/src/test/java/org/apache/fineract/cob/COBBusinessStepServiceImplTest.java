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
package org.apache.fineract.cob;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.apache.fineract.cob.data.BusinessStepNameAndOrder;
import org.apache.fineract.cob.domain.BatchBusinessStep;
import org.apache.fineract.cob.domain.BatchBusinessStepRepository;
import org.apache.fineract.cob.service.ReloaderService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.ApplicationContext;

class COBBusinessStepServiceImplTest {

    private static final String JOB_NAME = "LOAN_CLOSE_OF_BUSINESS";

    private final BatchBusinessStepRepository batchBusinessStepRepository = mock(BatchBusinessStepRepository.class);
    private final ApplicationContext applicationContext = mock(ApplicationContext.class);
    private final ListableBeanFactory beanFactory = mock(ListableBeanFactory.class);
    private final COBBusinessStepServiceImpl underTest = new COBBusinessStepServiceImpl(batchBusinessStepRepository, applicationContext,
            beanFactory, mock(BusinessEventNotifierService.class), mock(ConfigurationDomainService.class), mock(ReloaderService.class));

    @Test
    void skipsAConfiguredStepThatHasNoBean() {
        when(batchBusinessStepRepository.findAllByJobName(JOB_NAME))
                .thenReturn(List.of(config("APPLY_CHARGE", 1L), config("EXTERNAL_ASSET_OWNER_TRANSFER", 2L)));
        when(beanFactory.getBeanNamesForType(TestBusinessStep.class)).thenReturn(new String[] { "applyCharge" });
        TestBusinessStep applyCharge = mock(TestBusinessStep.class);
        when(applyCharge.getEnumStyledName()).thenReturn("APPLY_CHARGE");
        when(applicationContext.getBean("applyCharge", TestBusinessStep.class)).thenReturn(applyCharge);

        Set<BusinessStepNameAndOrder> result = underTest.getCOBBusinessSteps(TestBusinessStep.class, JOB_NAME);

        assertThat(result).extracting(BusinessStepNameAndOrder::getStepName, BusinessStepNameAndOrder::getStepOrder)
                .containsExactly(tuple("applyCharge", 1L));
    }

    @Test
    void skipsABusinessStepThatIsNotConfiguredAlsoWithoutInfoLog() {
        when(batchBusinessStepRepository.findAllByJobName(JOB_NAME)).thenReturn(List.of(config("APPLY_CHARGE", 1L)));
        when(beanFactory.getBeanNamesForType(TestBusinessStep.class)).thenReturn(new String[] { "applyCharge", "interestRecalculation" });
        TestBusinessStep applyCharge = mock(TestBusinessStep.class);
        when(applyCharge.getEnumStyledName()).thenReturn("APPLY_CHARGE");
        when(applicationContext.getBean("applyCharge", TestBusinessStep.class)).thenReturn(applyCharge);
        TestBusinessStep interestRecalculation = mock(TestBusinessStep.class);
        when(interestRecalculation.getEnumStyledName()).thenReturn("LOAN_INTEREST_RECALCULATION");
        when(applicationContext.getBean("interestRecalculation", TestBusinessStep.class)).thenReturn(interestRecalculation);

        Set<BusinessStepNameAndOrder> result = underTest.getCOBBusinessSteps(TestBusinessStep.class, JOB_NAME);
        Set<BusinessStepNameAndOrder> inlineResult = underTest.getCOBBusinessSteps(TestBusinessStep.class, JOB_NAME, false);

        assertThat(result).extracting(BusinessStepNameAndOrder::getStepName, BusinessStepNameAndOrder::getStepOrder)
                .containsExactly(tuple("applyCharge", 1L));
        assertThat(inlineResult).extracting(BusinessStepNameAndOrder::getStepName, BusinessStepNameAndOrder::getStepOrder)
                .containsExactly(tuple("applyCharge", 1L));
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
