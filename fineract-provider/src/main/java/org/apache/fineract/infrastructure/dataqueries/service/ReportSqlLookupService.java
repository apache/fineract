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
package org.apache.fineract.infrastructure.dataqueries.service;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.dataqueries.domain.ReportType;
import org.apache.fineract.infrastructure.dataqueries.exception.ReportNotFoundException;
import org.apache.fineract.query.QStretchyParameter;
import org.apache.fineract.query.QStretchyReport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportSqlLookupService {

    private final SQLQueryFactory sqlQueryFactory;

    @Transactional(readOnly = true)
    public String getSql(final String name, final String type) {
        if (name == null || type == null) {
            throw new IllegalArgumentException("Report name and type cannot be null");
        }
        if (!ReportType.isValidType(type)) {
            throw new IllegalArgumentException("Invalid report type provided");
        }

        final ReportType reportType = ReportType.fromValue(type);
        final String reportSql;
        switch (reportType) {
            case REPORT: {
                final QStretchyReport stretchyReport = QStretchyReport.stretchyReport;
                reportSql = sqlQueryFactory.select(stretchyReport.reportSql).from(stretchyReport).where(stretchyReport.reportName.eq(name))
                        .fetchFirst();
                break;
            }
            case PARAMETER: {
                final QStretchyParameter stretchyParameter = QStretchyParameter.stretchyParameter;
                reportSql = sqlQueryFactory.select(stretchyParameter.parameterSql).from(stretchyParameter)
                        .where(stretchyParameter.parameterName.eq(name)).fetchFirst();
                break;
            }
            default:
                throw new IllegalArgumentException("Invalid report type provided");
        }
        if (reportSql == null) {
            throw new ReportNotFoundException(name);
        }
        return reportSql;
    }
}
