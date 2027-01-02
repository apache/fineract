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
package org.apache.fineract.infrastructure.codes.service;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.codes.exception.CodeValueNotFoundException;
import org.apache.fineract.infrastructure.codes.mapper.CodeValueMapper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.query.QMCode;
import org.apache.fineract.query.QMCodeValue;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CodeValueReadPlatformServiceImpl implements CodeValueReadPlatformService {

    private final SQLQueryFactory queryFactory;
    private final PlatformSecurityContext context;
    private final CodeValueRepository codeValueRepository;
    private final CodeValueMapper codeValueMapper;

    private final QMCode code = new QMCode("c");
    private final QMCodeValue cv = new QMCodeValue("cv");

    @Override
    @Cacheable(value = "code_values", key = "{T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier(), 'cv', #code}")
    public List<CodeValueData> retrieveCodeValuesByCode(final String code) {

        this.context.authenticatedUser();

        return queryFactory.select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory).from(cv)
                .innerJoin(this.code).on(cv.codeId.eq(this.code.id)).where(this.code.codeName.like(code), cv.isActive.isTrue())
                .orderBy(cv.orderPosition.asc()).fetch().stream()
                .map(row -> CodeValueData.instance(row.get(cv.id).longValue(), row.get(cv.codeValue), row.get(cv.orderPosition),
                        row.get(cv.codeDescription), row.get(cv.isActive), row.get(cv.isMandatory)))
                // mutable like the old JdbcTemplate result: AccountingRuleApiResource calls addAll() on it
                .collect(Collectors.toCollection(ArrayList::new));
    }

    // The suffix tells this apart from retrieveCodeValuesByCode(..), which keys the same cache on the code *name*:
    // with the shared 'cv' suffix a code named "7" and the code with id 7 answered each other's values.
    @Override
    @Cacheable(value = "code_values", key = "{T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier(), 'cv_by_code_id', #codeId}")
    public Collection<CodeValueData> retrieveAllCodeValues(final Long codeId) {

        this.context.authenticatedUser();

        if (codeId == null || codeId < Integer.MIN_VALUE || codeId > Integer.MAX_VALUE) {
            return new ArrayList<>();
        }

        return queryFactory.select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory).from(cv)
                .innerJoin(this.code).on(cv.codeId.eq(this.code.id)).where(this.code.id.eq(codeId.intValue()))
                .orderBy(cv.orderPosition.asc()).fetch().stream()
                .map(row -> CodeValueData.instance(row.get(cv.id).longValue(), row.get(cv.codeValue), row.get(cv.orderPosition),
                        row.get(cv.codeDescription), row.get(cv.isActive), row.get(cv.isMandatory)))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    @Cacheable(value = "code_values", key = "{T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier(), 'cv_by_id', #codeValueId}")
    public CodeValueData retrieveCodeValue(final Long codeValueId) {

        this.context.authenticatedUser();

        if (codeValueId == null || codeValueId < Integer.MIN_VALUE || codeValueId > Integer.MAX_VALUE) {
            throw new CodeValueNotFoundException(codeValueId);
        }

        CodeValueData codeValueData = new CodeValueData();

        // returns null if nothing found does not throw.
        Tuple result = queryFactory.select(cv.id, cv.codeValue, cv.codeDescription, cv.orderPosition, cv.isActive, cv.isMandatory).from(cv)
                .innerJoin(code).on(cv.codeId.eq(code.id)).where(cv.id.eq(codeValueId.intValue())).fetchOne();

        if (result == null) {
            throw new CodeValueNotFoundException(codeValueId);
        }

        codeValueData.setId(result.get(cv.id).longValue());
        codeValueData.setName(result.get(cv.codeValue));
        codeValueData.setDescription(result.get(cv.codeDescription));
        codeValueData.setPosition(result.get(cv.orderPosition));
        codeValueData.setActive(result.get(cv.isActive));
        codeValueData.setMandatory(result.get(cv.isMandatory));

        return codeValueData;
    }

    @Override
    public List<CodeValueData> retrieveAllCodeValues(String codeName) {
        // TODO: review whether it is needed.
        this.context.authenticatedUser();
        return codeValueMapper.map(codeValueRepository.findByCodeName(codeName));
    }

    @Override
    public CodeValueData retrieveCodeValue(String codeName, Long codeValueId) {
        // TODO: review whether it is needed.
        this.context.authenticatedUser();
        CodeValueData codeValueData = codeValueMapper.map(codeValueRepository.findByCodeNameAndId(codeName, codeValueId));
        if (codeValueData == null) {
            throw new CodeValueNotFoundException(codeName, codeValueId);
        }
        return codeValueData;
    }
}
