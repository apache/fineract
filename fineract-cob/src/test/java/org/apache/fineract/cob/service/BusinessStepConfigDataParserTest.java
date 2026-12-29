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
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import org.apache.fineract.cob.data.BusinessStep;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;

class BusinessStepConfigDataParserTest {

    private final BusinessStepConfigDataParser underTest = new BusinessStepConfigDataParser(new FromJsonHelper());

    @Test
    void returnsEmptyListWhenBusinessStepsArrayIsMissing() {
        final List<BusinessStep> result = underTest.parseUpdate(JsonCommand.from("{}"));

        assertThat(result).isEmpty();
    }

    @Test
    void parsesValidBusinessSteps() {
        final String json = "{\"businessSteps\":[{\"stepName\":\"APPLY_CHARGE\",\"order\":1},{\"stepName\":\"LOAN_CLOSE\",\"order\":2}]}";

        final List<BusinessStep> result = underTest.parseUpdate(JsonCommand.from(json));

        assertThat(result).extracting(BusinessStep::getStepName, BusinessStep::getOrder).containsExactly(tuple("APPLY_CHARGE", 1L),
                tuple("LOAN_CLOSE", 2L));
    }
}
