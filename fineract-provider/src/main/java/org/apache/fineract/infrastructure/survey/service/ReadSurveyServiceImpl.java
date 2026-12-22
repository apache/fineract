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
package org.apache.fineract.infrastructure.survey.service;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.DatePath;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.sql.SQLQueryFactory;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableReadService;
import org.apache.fineract.infrastructure.dataqueries.service.GenericDataService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.survey.data.ClientScoresOverview;
import org.apache.fineract.infrastructure.survey.data.LikelihoodStatus;
import org.apache.fineract.infrastructure.survey.data.SurveyDataTableData;
import org.apache.fineract.query.QPpiLikelihoods;
import org.apache.fineract.query.QPpiLikelihoodsPpi;
import org.apache.fineract.query.QPpiScores;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class ReadSurveyServiceImpl implements ReadSurveyService {

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;
    private final SqlValidator sqlValidator;
    private final GenericDataService genericDataService;
    private final DatatableReadService datatableReadService;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final SQLQueryFactory queryFactory;

    @Override
    public List<SurveyDataTableData> retrieveAllSurveys() {

        String sql = this.retrieveAllSurveySQL("");

        final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql);

        final List<SurveyDataTableData> surveyDataTables = new ArrayList<>();
        while (rs.next()) {
            final String appTableName = rs.getString("application_table_name");
            final String registeredDatatableName = rs.getString("registered_table_name");
            final String entitySubType = rs.getString("entity_subtype");
            final boolean enabled = rs.getBoolean("enabled");
            final List<ResultsetColumnHeaderData> columnHeaderData = this.genericDataService
                    .fillResultsetColumnHeaders(registeredDatatableName);

            surveyDataTables.add(SurveyDataTableData
                    .create(DatatableData.create(appTableName, registeredDatatableName, entitySubType, columnHeaderData), enabled));
        }

        return surveyDataTables;
    }

    private String retrieveAllSurveySQL(String andClause) {
        // PERMITTED datatables
        return "select application_table_name, cf.enabled, registered_table_name, entity_subtype" + " from x_registered_table "
                + " left join c_configuration cf on x_registered_table.registered_table_name = cf.name " + " where exists" + " (select 'f'"
                + " from m_appuser_role ur " + " join m_role r on r.id = ur.role_id"
                + " left join m_role_permission rp on rp.role_id = r.id" + " left join m_permission p on p.id = rp.permission_id"
                + " where ur.appuser_id = " + this.context.authenticatedUser().getId()
                + " and (p.code in ('ALL_FUNCTIONS', 'ALL_FUNCTIONS_READ') or p.code = concat('READ_', registered_table_name))) "
                + " and x_registered_table.category = " + DataTableApiConstant.CATEGORY_PPI + andClause
                + " order by application_table_name, registered_table_name";
    }

    @Override
    public SurveyDataTableData retrieveSurvey(String surveyName) {
        sqlValidator.validate(surveyName);
        final String sql = "select cf.enabled, application_table_name, registered_table_name, entity_subtype" + " from x_registered_table "
                + " left join c_configuration cf on x_registered_table.registered_table_name = cf.name " + " where exists" + " (select 'f'"
                + " from m_appuser_role ur " + " join m_role r on r.id = ur.role_id"
                + " left join m_role_permission rp on rp.role_id = r.id" + " left join m_permission p on p.id = rp.permission_id"
                + " where ur.appuser_id = ? and registered_table_name=?"
                + " and (p.code in ('ALL_FUNCTIONS', 'ALL_FUNCTIONS_READ') or p.code = concat('READ_', registered_table_name))) "
                + " order by application_table_name, registered_table_name";

        SurveyDataTableData datatableData = null;

        final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql, new Object[] { this.context.authenticatedUser().getId(), surveyName }); // NOSONAR
        if (rs.next()) {
            final String appTableName = rs.getString("application_table_name");
            final String registeredDatatableName = rs.getString("registered_table_name");
            final String entitySubType = rs.getString("entity_subtype");
            final boolean enabled = rs.getBoolean("enabled");
            final List<ResultsetColumnHeaderData> columnHeaderData = this.genericDataService
                    .fillResultsetColumnHeaders(registeredDatatableName);
            datatableData = SurveyDataTableData
                    .create(DatatableData.create(appTableName, registeredDatatableName, entitySubType, columnHeaderData), enabled);

        }

        return datatableData;
    }

    @Override
    public List<ClientScoresOverview> retrieveClientSurveyScoreOverview(String surveyName, Long clientId) {
        sqlValidator.validate(surveyName);
        final String registeredSurveyName = retrievePermittedSurveyName(surveyName);
        if (registeredSurveyName == null) {
            return List.of();
        }

        final String sql = "SELECT  tz.id, lkh.name, lkh.code, poverty_line, tz.date, tz.score FROM "
                + sqlGenerator.escape(registeredSurveyName) + " tz" + " JOIN ppi_likelihoods_ppi lkp on lkp.ppi_name = ? AND enabled = ? "
                + " JOIN ppi_scores sc on score_from  <= tz.score AND score_to >=tz.score"
                + " JOIN ppi_poverty_line pvl on pvl.likelihood_ppi_id = lkp.id AND pvl.score_id = sc.id"
                + " JOIN ppi_likelihoods lkh on lkh.id = lkp.likelihood_id " + " WHERE  client_id = ? ";

        final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql,
                new Object[] { registeredSurveyName, LikelihoodStatus.ENABLED, clientId });

        List<ClientScoresOverview> scoresOverviews = new ArrayList<>();

        while (rs.next()) {
            scoresOverviews.add(new ClientScoresOverview().setLikelihoodCode(rs.getString("code")).setLikelihoodName(rs.getString("name"))
                    .setScore(rs.getLong("score")).setPovertyLine(rs.getDouble("poverty_line")).setDate(rs.getDate("date").toLocalDate())
                    .setId(rs.getLong("id")).setSurveyName(registeredSurveyName));
        }
        return scoresOverviews;
    }

    @Override
    public List<ClientScoresOverview> retrieveClientSurveyScoreOverview(Long clientId) {
        final String surveyNameSql = retrieveAllSurveyNameSQL();
        final SqlRowSet surveyNames = this.jdbcTemplate.queryForRowSet(surveyNameSql);

        List<ClientScoresOverview> scoresOverviews = new ArrayList<>();

        while (surveyNames.next()) {
            final String surveyName = surveyNames.getString("name");
            final PathBuilder<Object> tz = new PathBuilder<>(Object.class, surveyName);
            final NumberPath<Long> id = tz.getNumber("id", Long.class);
            final NumberPath<Long> dynamicClientId = tz.getNumber("client_id", Long.class);
            final NumberPath<Integer> score = tz.getNumber("score", Integer.class);
            final NumberPath<Double> povertyLine = new PathBuilder<>(Object.class, "pvl").getNumber("poverty_line", Double.class);
            final DatePath<java.sql.Date> date = tz.getDate("date", java.sql.Date.class);
            final QPpiLikelihoodsPpi lkp = new QPpiLikelihoodsPpi("lkp");
            final QPpiScores sc = new QPpiScores("sc");
            final QPpiLikelihoods lkh = new QPpiLikelihoods("lkh");
            final PathBuilder<Object> pvl = new PathBuilder<>(Object.class, "pvl");
            final NumberPath<Long> pvlLikelihoodPpiId = pvl.getNumber("likelihood_ppi_id", Long.class);
            final NumberPath<Long> pvlScoreId = pvl.getNumber("score_id", Long.class);

            List<Tuple> rows = this.queryFactory.select(id, lkh.name, lkh.code, povertyLine, date, score).from(tz).innerJoin(lkp)
                    .on(lkp.ppiName.eq(surveyName).and(lkp.enabled.eq((int) LikelihoodStatus.ENABLED))).innerJoin(sc)
                    .on(sc.scoreFrom.loe(score).and(sc.scoreTo.goe(score))).innerJoin(pvl)
                    .on(pvlLikelihoodPpiId.eq(lkp.id).and(pvlScoreId.eq(sc.id))).innerJoin(lkh).on(lkh.id.eq(lkp.likelihoodId))
                    .where(dynamicClientId.eq(clientId)).fetch();

            for (Tuple row : rows) {
                scoresOverviews.add(new ClientScoresOverview().setLikelihoodCode(row.get(lkh.code)).setLikelihoodName(row.get(lkh.name))
                        .setScore(row.get(score).longValue()).setPovertyLine(row.get(povertyLine)).setDate(row.get(date).toLocalDate())
                        .setId(row.get(id)).setSurveyName(surveyName));
            }
        }

        return scoresOverviews;
    }

    private String retrieveAllSurveyNameSQL() {
        return retrieveAllSurveyNameSQL("");
    }

    private String retrieveAllSurveyNameSQL(String andClause) {
        // PERMITTED datatables
        return "select cf.name from x_registered_table " + " join c_configuration cf on x_registered_table.registered_table_name = cf.name "
                + " where exists" + " (select 'f'" + " from m_appuser_role ur " + " join m_role r on r.id = ur.role_id"
                + " left join m_role_permission rp on rp.role_id = r.id" + " left join m_permission p on p.id = rp.permission_id"
                + " where ur.appuser_id = " + this.context.authenticatedUser().getId()
                + " and (p.code in ('ALL_FUNCTIONS', 'ALL_FUNCTIONS_READ') or p.code = concat('READ_', registered_table_name))) "
                + " and x_registered_table.category = " + DataTableApiConstant.CATEGORY_PPI + andClause
                + " order by application_table_name, registered_table_name";
    }

    private String retrievePermittedSurveyName(String surveyName) {
        final String sql = retrieveAllSurveyNameSQL(" and x_registered_table.registered_table_name = ?");
        final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql, surveyName);
        if (rs.next()) {
            final String registeredSurveyName = rs.getString("name");
            sqlValidator.validate(registeredSurveyName);
            return registeredSurveyName;
        }
        return null;
    }

    @Override
    public GenericResultsetData retrieveSurveyEntry(String surveyName, Long clientId, Long entryId) {

        return datatableReadService.retrieveDataTableGenericResultSet(surveyName, clientId, null, entryId);

    }
}
