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

import java.util.Set;
import java.util.SortedMap;
import org.apache.fineract.cob.data.BusinessStepNameAndOrder;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.jspecify.annotations.NonNull;

public interface COBBusinessStepService {

    <T extends COBBusinessStep<S>, S extends AbstractPersistableCustom<Long>> S run(SortedMap<Long, String> executionMap, S item);

    /**
     * Returns the configured business steps of the job that have a business step bean. Writes the configured steps
     * without a bean and the business steps that are not configured to the log at INFO level.
     */
    @NonNull
    default <T extends COBBusinessStep<S>, S extends AbstractPersistableCustom<Long>> Set<BusinessStepNameAndOrder> getCOBBusinessSteps(
            Class<T> businessStepClass, String cobJobName) {
        return getCOBBusinessSteps(businessStepClass, cobJobName, true);
    }

    /**
     * Returns the configured business steps of the job that have a business step bean.
     *
     * @param logStepConfiguration
     *            if true, write the configured steps without a bean and the business steps that are not configured to
     *            the log at INFO level. If false, write them at DEBUG level. Use false for calls that occur frequently,
     *            for example inline COB.
     */
    @NonNull
    <T extends COBBusinessStep<S>, S extends AbstractPersistableCustom<Long>> Set<BusinessStepNameAndOrder> getCOBBusinessSteps(
            Class<T> businessStepClass, String cobJobName, boolean logStepConfiguration);
}
