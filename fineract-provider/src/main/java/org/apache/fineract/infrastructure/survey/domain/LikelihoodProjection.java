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
package org.apache.fineract.infrastructure.survey.domain;

import static org.apache.fineract.query.QPpiLikelihoods.ppiLikelihoods;
import static org.apache.fineract.query.QPpiLikelihoodsPpi.ppiLikelihoodsPpi;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import java.util.Objects;
import org.apache.fineract.infrastructure.survey.data.LikelihoodData;

public final class LikelihoodProjection extends MappingProjection<LikelihoodData> {

    public LikelihoodProjection() {
        super(LikelihoodData.class, ppiLikelihoodsPpi.id, ppiLikelihoods.code, ppiLikelihoods.name, ppiLikelihoodsPpi.enabled);
    }

    @Override
    protected LikelihoodData map(final Tuple row) {
        return new LikelihoodData().setResourceId(Objects.requireNonNull(row.get(ppiLikelihoodsPpi.id)))
                .setLikeliHoodName(row.get(ppiLikelihoods.name)).setLikeliHoodCode(row.get(ppiLikelihoods.code))
                .setEnabled(Objects.requireNonNull(row.get(ppiLikelihoodsPpi.enabled)).longValue());
    }
}
