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
package org.apache.fineract.infrastructure.reportmailingjob.service;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobConfigurationData;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobConfigurationNotFoundException;
import org.apache.fineract.query.QMReportMailingJobConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportMailingJobConfigurationReadPlatformServiceImpl implements ReportMailingJobConfigurationReadPlatformService {

    private static final QMReportMailingJobConfiguration RMJC = new QMReportMailingJobConfiguration("rmjc");

    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;

    @Override
    public Collection<ReportMailingJobConfigurationData> retrieveAllReportMailingJobConfigurations() {
        final ReportMailingJobConfigurationMapper mapper = new ReportMailingJobConfigurationMapper();
        final String sql = "select " + mapper.reportMailingJobConfigurationSchema();

        return this.jdbcTemplate.query(sql, mapper); // NOSONAR
    }

    @Override
    public ReportMailingJobConfigurationData retrieveReportMailingJobConfiguration(final String name) {
        final Tuple row = this.queryFactory.select(RMJC.id, RMJC.name, RMJC.value).from(RMJC).where(RMJC.name.eq(name)).fetchOne();

        if (row == null) {
            throw new ReportMailingJobConfigurationNotFoundException(name);
        }

        final Integer id = row.get(RMJC.id);
        final String configurationName = row.get(RMJC.name);
        final String value = row.get(RMJC.value);

        return ReportMailingJobConfigurationData.newInstance(id, configurationName, value);
    }

    private static final class ReportMailingJobConfigurationMapper implements RowMapper<ReportMailingJobConfigurationData> {

        private String reportMailingJobConfigurationSchema() {
            return "rmjc.id, rmjc.name, rmjc.value " + "from m_report_mailing_job_configuration rmjc";
        }

        @Override
        public ReportMailingJobConfigurationData mapRow(ResultSet rs, int rowNum) throws SQLException {
            final Integer id = JdbcSupport.getInteger(rs, "id");
            final String name = rs.getString("name");
            final String value = rs.getString("value");

            return ReportMailingJobConfigurationData.newInstance(id, name, value);
        }
    }
}
