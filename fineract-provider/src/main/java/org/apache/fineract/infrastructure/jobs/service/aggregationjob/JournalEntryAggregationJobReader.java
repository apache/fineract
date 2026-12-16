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
package org.apache.fineract.infrastructure.jobs.service.aggregationjob;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.migration.TenantDataSourceFactory;
import org.apache.fineract.infrastructure.jobs.service.aggregationjob.data.JournalEntryAggregationSummaryData;
import org.springframework.batch.core.annotation.BeforeStep;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.database.JdbcCursorItemReader;
import org.springframework.stereotype.Component;

@Component
@StepScope
public class JournalEntryAggregationJobReader extends JdbcCursorItemReader<JournalEntryAggregationSummaryData> {

    private LocalDate aggregatedOnDateFrom;
    private LocalDate aggregatedOnDateTo;

    public JournalEntryAggregationJobReader(TenantDataSourceFactory tenantDataSourceFactory, DatabaseTypeResolver databaseTypeResolver) {
        super(tenantDataSourceFactory.create(ThreadLocalContextUtil.getTenant()), buildAggregationQuery(databaseTypeResolver),
                JournalEntryAggregationJobReader::mapRow);
    }

    @BeforeStep
    public void beforeStep(StepExecution stepExecution) {
        ExecutionContext ctx = stepExecution.getJobExecution().getExecutionContext();

        this.aggregatedOnDateFrom = (LocalDate) ctx.get(JournalEntryAggregationJobConstant.AGGREGATED_ON_DATE_FROM);
        this.aggregatedOnDateTo = (LocalDate) ctx.get(JournalEntryAggregationJobConstant.AGGREGATED_ON_DATE_TO);

        setPreparedStatementSetter(ps -> {
            ps.setObject(1, aggregatedOnDateFrom);
            ps.setObject(2, aggregatedOnDateTo);
        });

    }

    private static JournalEntryAggregationSummaryData mapRow(ResultSet rs, int rowNum) throws SQLException {
        return JournalEntryAggregationSummaryData.builder() //
                .glAccountId(rs.getLong("glAccountId")) //
                .productId(rs.getLong("productId")) //
                .office(rs.getLong("officeId")) //
                .entityTypeEnum(rs.getLong("entityTypeEnum")) //
                .currencyCode(rs.getString("currencyCode")) //
                .submittedOnDate(ThreadLocalContextUtil.getBusinessDate()) //
                .aggregatedOnDate(JdbcSupport.getLocalDate(rs, "aggregatedOnDate")) //
                .externalOwnerId(JdbcSupport.getLong(rs, "externalOwner")) //
                .originatorExternalIds(rs.getString("originatorExternalIds")) //
                .debitAmount(rs.getBigDecimal("debitAmount")) //
                .creditAmount(rs.getBigDecimal("creditAmount")) //
                .manualEntry(false) //
                .build(); //
    }

    private static String buildAggregationQuery(DatabaseTypeResolver databaseTypeResolver) {
        // No DISTINCT in the PostgreSQL variant: a loan has an originator only once and its external id is unique.
        // CockroachDB does not accept DISTINCT together with ORDER BY in an aggregate.
        String aggregateFunction = databaseTypeResolver.isMySQL()
                ? "GROUP_CONCAT(DISTINCT mlo.external_id ORDER BY mlo.external_id SEPARATOR ', ')"
                : "STRING_AGG(mlo.external_id, ', ' ORDER BY mlo.external_id)";
        return """
                SELECT
                    je.productId,
                    je.glAccountId,
                    je.entityTypeEnum,
                    je.officeId,
                    je.externalOwner,
                    je.originatorExternalIds,
                    SUM(CASE WHEN je.type_enum = 2 THEN je.amount ELSE 0 END) AS debitAmount,
                    SUM(CASE WHEN je.type_enum = 1 THEN je.amount ELSE 0 END) AS creditAmount,
                    je.aggregatedOnDate,
                    je.currencyCode
                FROM (
                    SELECT
                        COALESCE(
                            loan_product.id,
                            savings_product.id,
                            prov_product.id,
                            share_product.id,
                            wc_loan_product.id
                        ) AS productId,
                        acc_gl_account.id AS glAccountId,
                        acc_gl_journal_entry.entity_type_enum AS entityTypeEnum,
                        acc_gl_journal_entry.office_id AS officeId,
                        aw.owner_id AS externalOwner,
                        CASE acc_gl_journal_entry.entity_type_enum
                            WHEN 1 THEN (SELECT {aggregateFunction}
                                         FROM m_loan_originator_mapping mlom
                                         JOIN m_loan_originator mlo ON mlo.id = mlom.originator_id
                                         WHERE mlom.loan_id = loan.id)
                            WHEN 6 THEN (SELECT {aggregateFunction}
                                         FROM m_wc_loan_originator_mapping mlom
                                         JOIN m_loan_originator mlo ON mlo.id = mlom.originator_id
                                         WHERE mlom.loan_id = wc_loan.id)
                        END AS originatorExternalIds,
                        acc_gl_journal_entry.type_enum,
                        acc_gl_journal_entry.amount,
                        acc_gl_journal_entry.submitted_on_date AS aggregatedOnDate,
                        acc_gl_journal_entry.currency_code AS currencyCode
                    FROM acc_gl_account
                    JOIN acc_gl_journal_entry
                        ON acc_gl_account.id = acc_gl_journal_entry.account_id

                    -- entity_type_enum = 1 → LOAN
                    LEFT JOIN m_loan loan
                        ON loan.id = acc_gl_journal_entry.entity_id
                        AND acc_gl_journal_entry.entity_type_enum = 1
                    LEFT JOIN m_product_loan loan_product
                        ON loan_product.id = loan.product_id
                        AND acc_gl_journal_entry.entity_type_enum = 1

                    -- entity_type_enum = 2 → SAVING
                    LEFT JOIN m_savings_account savings
                        ON savings.id = acc_gl_journal_entry.entity_id
                        AND acc_gl_journal_entry.entity_type_enum = 2
                    LEFT JOIN m_savings_product savings_product
                        ON savings_product.id = savings.product_id
                        AND acc_gl_journal_entry.entity_type_enum = 2

                    -- entity_type_enum = 3 → PROVISIONING
                    LEFT JOIN m_provisioning_history prov
                        ON prov.id = acc_gl_journal_entry.entity_id
                        AND acc_gl_journal_entry.entity_type_enum = 3
                    LEFT JOIN m_loanproduct_provisioning_entry prov_entry
                        ON prov_entry.history_id = prov.id
                        AND acc_gl_journal_entry.entity_type_enum = 3
                    LEFT JOIN m_product_loan prov_product
                        ON prov_product.id = prov_entry.product_id
                        AND acc_gl_journal_entry.entity_type_enum = 3

                    -- entity_type_enum = 4 → SHARED
                    LEFT JOIN m_share_account share
                        ON share.id = acc_gl_journal_entry.entity_id
                        AND acc_gl_journal_entry.entity_type_enum = 4
                    LEFT JOIN m_share_product share_product
                        ON share_product.id = share.product_id
                        AND acc_gl_journal_entry.entity_type_enum = 4

                    -- entity_type_enum = 6 → WORKING CAPITAL LOAN
                    LEFT JOIN m_wc_loan wc_loan
                        ON wc_loan.id = acc_gl_journal_entry.entity_id
                        AND acc_gl_journal_entry.entity_type_enum = 6
                    LEFT JOIN m_wc_loan_product wc_loan_product
                        ON wc_loan_product.id = wc_loan.product_id
                        AND acc_gl_journal_entry.entity_type_enum = 6

                    -- external owner
                    LEFT JOIN m_external_asset_owner_journal_entry_mapping aw
                        ON aw.journal_entry_id = acc_gl_journal_entry.id

                    WHERE acc_gl_journal_entry.submitted_on_date > ?
                      AND acc_gl_journal_entry.submitted_on_date <= ?
                ) je
                 GROUP BY
                    je.productId,
                    je.glAccountId,
                    je.externalOwner,
                    je.originatorExternalIds,
                    je.aggregatedOnDate,
                    je.currencyCode,
                    je.entityTypeEnum,
                    je.officeId
                """.replace("{aggregateFunction}", aggregateFunction);
    }
}
