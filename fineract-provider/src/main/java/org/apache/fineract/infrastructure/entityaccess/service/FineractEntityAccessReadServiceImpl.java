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
package org.apache.fineract.infrastructure.entityaccess.service;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.StringExpression;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.entityaccess.data.FineractEntityRelationData;
import org.apache.fineract.infrastructure.entityaccess.data.FineractEntityToEntityMappingData;
import org.apache.fineract.infrastructure.entityaccess.data.FineractOfficeEntityAccessData;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityAccessType;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelation;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelationRepository;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelationRepositoryWrapper;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityToEntityMappingRepository;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.query.QMCharge;
import org.apache.fineract.query.QMEntityRelation;
import org.apache.fineract.query.QMEntityToEntityMapping;
import org.apache.fineract.query.QMOffice;
import org.apache.fineract.query.QMProductLoan;
import org.apache.fineract.query.QMRole;
import org.apache.fineract.query.QMSavingsProduct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FineractEntityAccessReadServiceImpl implements FineractEntityAccessReadService {

    public static final String OFFICE_ENTITY_ACCESS_CACHE_NAME = "officeEntityAccess";

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory sqlQueryFactory;
    private static final Set<String> OFFICE_RELATION_CODE_NAMES = Set.of(FineractEntityAccessType.OFFICE_ACCESS_TO_LOAN_PRODUCTS.getStr(),
            FineractEntityAccessType.OFFICE_ACCESS_TO_SAVINGS_PRODUCTS.getStr(),
            FineractEntityAccessType.OFFICE_ACCESS_TO_CHARGES.getStr());
    // m_entity_relation code names and entity types; the role relations have no FineractEntityAccessType
    private static final String ROLE_ACCESS_TO_LOAN_PRODUCTS = "role_access_to_loan_products";
    private static final String ROLE_ACCESS_TO_SAVINGS_PRODUCTS = "role_access_to_savings_products";
    private static final int OFFICE_ENTITY_TYPE = 1;
    private static final int LOAN_PRODUCT_ENTITY_TYPE = 2;
    private static final int SAVINGS_PRODUCT_ENTITY_TYPE = 3;
    private static final int CHARGE_ENTITY_TYPE = 4;
    private static final int ROLE_ENTITY_TYPE = 5;
    private final FineractEntityRelationRepositoryWrapper fineractEntityRelationRepository;
    private final FineractEntityRelationRepository entityRelationRepository;
    private final FineractEntityToEntityMappingRepository fineractEntityToEntityMappingRepository;
    private final OfficeRepository officeRepository;
    private final OfficeRepositoryWrapper officeRepositoryWrapper;

    @Autowired
    public FineractEntityAccessReadServiceImpl(final PlatformSecurityContext context, final JdbcTemplate jdbcTemplate,
            final FineractEntityRelationRepositoryWrapper fineractEntityRelationRepository,
            final FineractEntityRelationRepository entityRelationRepository,
            final FineractEntityToEntityMappingRepository fineractEntityToEntityMappingRepository, final OfficeRepository officeRepository,
            final OfficeRepositoryWrapper officeRepositoryWrapper, final SQLQueryFactory sqlQueryFactory) {
        this.context = context;
        this.jdbcTemplate = jdbcTemplate;
        this.sqlQueryFactory = sqlQueryFactory;
        this.fineractEntityRelationRepository = fineractEntityRelationRepository;
        this.entityRelationRepository = entityRelationRepository;
        this.fineractEntityToEntityMappingRepository = fineractEntityToEntityMappingRepository;
        this.officeRepository = officeRepository;
        this.officeRepositoryWrapper = officeRepositoryWrapper;
    }

    @Override
    public Collection<FineractEntityRelationData> retrieveAllSupportedMappingTypes() {
        EntityRelationMapper entityMapper = new EntityRelationMapper();
        final String sql = entityMapper.schema();
        final Collection<FineractEntityRelationData> mapTypes = this.jdbcTemplate.query(sql, entityMapper, new Object[] {});
        return mapTypes;
    }

    private static final class EntityRelationMapper implements RowMapper<FineractEntityRelationData> {

        private static final String ENTITY_RELATION_SCHEMA = "select id as id,code_name as mapping_Types from m_entity_relation ";

        private String schema() {
            return ENTITY_RELATION_SCHEMA;
        }

        @Override
        public FineractEntityRelationData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            final Long mappingTypesId = rs.getLong("id");
            final String mappingTypes = rs.getString("mapping_Types");
            return FineractEntityRelationData.getMappingTypes(mappingTypesId, mappingTypes);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<FineractEntityToEntityMappingData> retrieveEntityToEntityMappings(final Long mapId, final Long fromId,
            final Long toId) {
        final Collection<FineractEntityToEntityMappingData> mapTypes = fetchEntityToEntityMappings(mapId, fromId, toId);
        if (!isOfficeRelation(mapId)) {
            return mapTypes;
        }
        final Set<Long> visibleOfficeIds = Set
                .copyOf(this.officeRepository.findIdsByHierarchyLike(this.context.authenticatedUser().getOffice().getHierarchy() + "%"));
        return mapTypes.stream().filter(mapping -> visibleOfficeIds.contains(mapping.getFromId())).toList();
    }

    /**
     * Lists the mappings of one relation with the names of the mapped entities. A fromId or toId of 0 means "any"; a
     * null id matches nothing, as in the native query this replaced.
     */
    List<FineractEntityToEntityMappingData> fetchEntityToEntityMappings(final Long mapId, final Long fromId, final Long toId) {
        if (fromId == null || toId == null) {
            return List.of();
        }
        final QMEntityToEntityMapping eem = new QMEntityToEntityMapping("eem");
        final QMEntityRelation er = new QMEntityRelation("er");
        final QMOffice o = new QMOffice("o");
        final QMRole r = new QMRole("r");
        final QMProductLoan lp = new QMProductLoan("lp");
        final QMSavingsProduct sp = new QMSavingsProduct("sp");
        final QMCharge charge = new QMCharge("charge");

        final StringExpression fromName = new CaseBuilder()
                .when(er.codeName.in(FineractEntityAccessType.OFFICE_ACCESS_TO_LOAN_PRODUCTS.getStr(),
                        FineractEntityAccessType.OFFICE_ACCESS_TO_SAVINGS_PRODUCTS.getStr(),
                        FineractEntityAccessType.OFFICE_ACCESS_TO_CHARGES.getStr()))
                .then(o.name).when(er.codeName.in(ROLE_ACCESS_TO_LOAN_PRODUCTS, ROLE_ACCESS_TO_SAVINGS_PRODUCTS)).then(r.name)
                .otherwise(Expressions.nullExpression(String.class));
        final StringExpression toName = new CaseBuilder()
                .when(er.codeName.in(FineractEntityAccessType.OFFICE_ACCESS_TO_LOAN_PRODUCTS.getStr(), ROLE_ACCESS_TO_LOAN_PRODUCTS))
                .then(lp.name)
                .when(er.codeName.in(FineractEntityAccessType.OFFICE_ACCESS_TO_SAVINGS_PRODUCTS.getStr(), ROLE_ACCESS_TO_SAVINGS_PRODUCTS))
                .then(sp.name).when(er.codeName.eq(FineractEntityAccessType.OFFICE_ACCESS_TO_CHARGES.getStr())).then(charge.name)
                .otherwise(Expressions.nullExpression(String.class));

        final SQLQuery<Tuple> query = this.sqlQueryFactory
                .select(eem.id, eem.relId, eem.fromId, eem.toId, eem.startDate, eem.endDate, fromName, toName).from(eem).innerJoin(er)
                .on(eem.relId.eq(er.id)).leftJoin(o).on(er.fromEntityType.eq(OFFICE_ENTITY_TYPE).and(eem.fromId.eq(o.id))).leftJoin(r)
                .on(er.fromEntityType.eq(ROLE_ENTITY_TYPE).and(eem.fromId.eq(r.id))).leftJoin(lp)
                .on(er.toEntityType.eq(LOAN_PRODUCT_ENTITY_TYPE).and(eem.toId.eq(lp.id))).leftJoin(sp)
                .on(er.toEntityType.eq(SAVINGS_PRODUCT_ENTITY_TYPE).and(eem.toId.eq(sp.id))).leftJoin(charge)
                .on(er.toEntityType.eq(CHARGE_ENTITY_TYPE).and(eem.toId.eq(charge.id))).where(er.id.eq(mapId));
        if (fromId != 0L) {
            query.where(eem.fromId.eq(fromId));
        }
        if (toId != 0L) {
            query.where(eem.toId.eq(toId));
        }
        return query.fetch().stream().map(row -> {
            final Date startDate = row.get(eem.startDate);
            final Date endDate = row.get(eem.endDate);
            return FineractEntityToEntityMappingData.getRelatedEntities(row.get(eem.id), row.get(eem.relId), row.get(eem.fromId),
                    row.get(eem.toId), startDate == null ? null : startDate.toLocalDate(), endDate == null ? null : endDate.toLocalDate(),
                    row.get(fromName), row.get(toName));
        }).toList();
    }

    private boolean isOfficeRelation(final Long mapId) {
        return this.entityRelationRepository.findById(mapId).map(FineractEntityRelation::getCodeName)
                .filter(OFFICE_RELATION_CODE_NAMES::contains).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<FineractEntityToEntityMappingData> retrieveOneMapping(final Long mapId) {
        final QMEntityToEntityMapping mapping = new QMEntityToEntityMapping("eem");
        final List<Tuple> rows = this.sqlQueryFactory
                .select(mapping.relId, mapping.fromId, mapping.toId, mapping.startDate, mapping.endDate).from(mapping)
                .where(mapping.id.eq(mapId)).fetch();
        return rows.stream().map(row -> {
            final Date startDate = row.get(mapping.startDate);
            final Date endDate = row.get(mapping.endDate);
            return FineractEntityToEntityMappingData.getRelatedEntities(row.get(mapping.relId), row.get(mapping.fromId),
                    row.get(mapping.toId), startDate == null ? null : startDate.toLocalDate(),
                    endDate == null ? null : endDate.toLocalDate());
        }).toList();
    }

    @Override
    @Cacheable(value = OFFICE_ENTITY_ACCESS_CACHE_NAME, key = "{T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier(), #accessType.str, #officeId, #includeSubOffices}")
    public FineractOfficeEntityAccessData retrieveOfficeEntityAccess(final FineractEntityAccessType accessType, final Long officeId,
            final boolean includeSubOffices) {
        final FineractEntityRelation relation = fineractEntityRelationRepository.findOneByCodeName(accessType.getStr());
        final String hierarchy = officeRepositoryWrapper.findOneWithNotFoundDetection(officeId).getHierarchy();
        final Set<Long> officeIds = new HashSet<>(officeRepository.findIdsByHierarchyIn(hierarchyWithAncestors(hierarchy)));
        if (includeSubOffices) {
            officeIds.addAll(officeRepository.findIdsByHierarchyLike(hierarchy + "%"));
        }
        return FineractOfficeEntityAccessData.from(fineractEntityToEntityMappingRepository.findByRelationId(relation), officeIds);
    }

    static Set<String> hierarchyWithAncestors(final String hierarchy) {
        final Set<String> hierarchies = new LinkedHashSet<>();
        for (int i = hierarchy.indexOf('.'); i >= 0; i = hierarchy.indexOf('.', i + 1)) {
            hierarchies.add(hierarchy.substring(0, i + 1));
        }
        return hierarchies;
    }
}
