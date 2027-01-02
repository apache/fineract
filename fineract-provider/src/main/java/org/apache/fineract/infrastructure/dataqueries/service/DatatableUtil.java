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

import static org.apache.fineract.infrastructure.core.serialization.DatatableCommandFromApiJsonDeserializer.DATATABLE_NAME_REGEX_PATTERN;
import static org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant.API_FIELD_NAME;
import static org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant.API_PARAM_DATATABLE_NAME;
import static org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant.TABLE_FIELD_ID;
import static org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant.TABLE_REGISTERED_TABLE;

import com.querydsl.core.types.Ops;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.spring.SpringExceptionTranslator;
import com.querydsl.sql.types.Null;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableNotFoundException;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableSystemErrorException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.query.QXRegisteredTable;
import org.apache.fineract.useradministration.domain.AppUser;
import org.jspecify.annotations.NonNull;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlRowSetResultSetExtractor;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DatatableUtil {

    private static final Configuration MYSQL = quotedConfiguration(MySQLTemplates.builder().quote().build());
    private static final Configuration POSTGRESQL = quotedConfiguration(PostgreSQLTemplates.builder().quote().build());

    private final SearchUtil searchUtil;
    private final JdbcTemplate jdbcTemplate;
    private final SqlValidator sqlValidator;
    private final PlatformSecurityContext context;
    private final GenericDataService genericDataService;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final SQLQueryFactory queryFactory;
    private static final char DOUBLE_QUOTE = '"';
    private static final char BACKTICK = '`';
    private static final Set<String> ALLOWED_SORT_DIRECTIONS = Set.of("ASC", "DESC");

    public boolean isMultirowDatatable(final List<ResultsetColumnHeaderData> columnHeaders) {
        return searchUtil.findFiltered(columnHeaders, e -> e.isNamed(TABLE_FIELD_ID)) != null;
    }

    public String getFKField(EntityTables entityTable) {
        return entityTable.getForeignKeyColumnNameOnDatatable();
    }

    public String validateDatatableRegistered(String datatable) {
        validateDatatableName(datatable);
        if (!isRegisteredDataTable(datatable)) {
            throw new DatatableNotFoundException(datatable);
        }
        return datatable;
    }

    public void validateDatatableName(final String name) {
        if (name == null || name.isEmpty()) {
            throw new PlatformDataIntegrityException("error.msg.datatables.datatable.null.name", "Data table name must not be blank.");
        } else if (!name.matches(DATATABLE_NAME_REGEX_PATTERN)) {
            throw new PlatformDataIntegrityException("error.msg.datatables.datatable.invalid.name.regex", "Invalid data table name.", name);
        }
        sqlValidator.validate(name);
    }

    public EntityTables resolveEntity(final String entityName) {
        EntityTables entityTable = EntityTables.fromEntityName(entityName);
        if (entityTable == null) {
            throw new PlatformDataIntegrityException("error.msg.invalid.application.table", "Invalid Datatable entity: " + entityName,
                    API_FIELD_NAME, entityName);
        }
        return entityTable;
    }

    @NonNull
    @Transactional(readOnly = true)
    public EntityTables queryForApplicationEntity(final String datatable) {
        sqlValidator.validate(datatable);
        if (datatable == null) {
            throw new DatatableNotFoundException(datatable);
        }
        QXRegisteredTable xRegisteredTable = new QXRegisteredTable("xRegisteredTable");
        List<String> result = queryFactory.select(xRegisteredTable.applicationTableName).from(xRegisteredTable)
                .where(xRegisteredTable.registeredTableName.eq(datatable)).fetch();
        if (result.isEmpty()) {
            throw new DatatableNotFoundException(datatable);
        }
        return resolveEntity(result.get(0));
    }

    public CommandProcessingResult checkMainResourceExistsWithinScope(@NonNull EntityTables entityTable, final Long appTableId) {
        final List<Object> params = new ArrayList<>();
        final String sql = dataScopedSQL(entityTable, appTableId, params);
        log.debug("data scoped sql: {}", sql);
        final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql, params.toArray());

        if (!rs.next()) {
            throw new DatatableNotFoundException(entityTable, appTableId);
        }
        final Long officeId = (Long) rs.getObject("officeId");
        final Long groupId = (Long) rs.getObject("groupId");
        final Long clientId = (Long) rs.getObject("clientId");
        final Long savingsId = (Long) rs.getObject("savingsId");
        final Long loanId = (Long) rs.getObject("loanId");
        final Long transactionId = (Long) rs.getObject("transactionId");
        final Long entityId = (Long) rs.getObject("entityId");

        if (rs.next()) {
            throw new DatatableSystemErrorException("System Error: More than one row returned from data scoping query");
        }

        return new CommandProcessingResultBuilder() //
                .withOfficeId(officeId) //
                .withGroupId(groupId) //
                .withClientId(clientId) //
                .withSavingsId(savingsId) //
                .withLoanId(loanId) //
                .withTransactionId(transactionId == null ? null : String.valueOf(transactionId)) //
                .withEntityId(entityId) //
                .build();
    }

    public String dataScopedSQL(@NonNull EntityTables entityTable, final Long appTableId, final List<Object> params) {
        // unfortunately have to, one way or another, be able to restrict data to the users office hierarchy. Here, a
        // few key tables are done. But if additional fields are needed on other tables the same pattern applies
        final AppUser currentUser = this.context.authenticatedUser();
        String officeHierarchy = currentUser.getOffice().getHierarchy();
        String hierarchyPattern = officeHierarchy + "%";
        // m_loan and m_savings_account are connected to an m_office through either an m_client or an m_group If both it
        // means it relates to an m_client that is in a group (still an m_client account)
        return switch (entityTable) {
            case LOAN -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select distinct x.* from ( "
                        + "(select o.id as officeId, l.group_id as groupId, l.client_id as clientId, null as savingsId, l.id as loanId, null as transactionId, null as entityId from m_loan l "
                        + getClientOfficeJoinCondition("l") + " where l.id = ?)" + " union all "
                        + "(select o.id as officeId, l.group_id as groupId, l.client_id as clientId, null as savingsId, l.id as loanId, null as transactionId, null as entityId from m_loan l "
                        + getGroupOfficeJoinCondition("l") + " where l.id = ?)" + " ) as x";
            }
            case SAVINGS -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select distinct x.* from ( "
                        + "(select o.id as officeId, s.group_id as groupId, s.client_id as clientId, s.id as savingsId, null as loanId, null as transactionId, null as entityId "
                        + "from m_savings_account s " + getClientOfficeJoinCondition("s") + " where s.id = ?)" + " union all "
                        + "(select o.id as officeId, s.group_id as groupId, s.client_id as clientId, s.id as savingsId, null as loanId, null as transactionId, null as entityId "
                        + "from m_savings_account s " + getGroupOfficeJoinCondition("s") + " where s.id = ?)" + " ) as x";
            }
            case SAVINGS_TRANSACTION -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select distinct x.* from ( "
                        + "(select o.id as officeId, s.group_id as groupId, s.client_id as clientId, s.id as savingsId, null as loanId, t.id as transactionId, null as entityId "
                        + "from m_savings_account_transaction t join m_savings_account s on t.savings_account_id = s.id "
                        + getClientOfficeJoinCondition("s") + " where t.id = ?)" + " union all "
                        + "(select o.id as officeId, s.group_id as groupId, s.client_id as clientId, s.id as savingsId, null as loanId, t.id as transactionId, null as entityId "
                        + "from m_savings_account_transaction t join m_savings_account s on t.savings_account_id = s.id "
                        + getGroupOfficeJoinCondition("s") + " where t.id = ?)" + " ) as x";
            }
            case CLIENT -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select o.id as officeId, null as groupId, c.id as clientId, null as savingsId, null as loanId, null as transactionId, null as entityId from m_client c "
                        + getOfficeJoinCondition("c") + " where c.id = ?";
            }
            case GROUP, CENTER -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select o.id as officeId, g.id as groupId, null as clientId, null as savingsId, null as loanId, null as transactionId, null as entityId from m_group g "
                        + getOfficeJoinCondition("g") + " where g.id = ?";
            }
            case OFFICE -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select o.id as officeId, null as groupId, null as clientId, null as savingsId, null as loanId, null as transactionId, null as entityId from m_office o "
                        + "where o.hierarchy like ? and o.id = ?";
            }
            case WC_LOAN -> {
                params.add(hierarchyPattern);
                params.add(appTableId);
                yield "select o.id as officeId, null as groupId, l.client_id as clientId, null as savingsId, l.id as loanId, null as transactionId, null as entityId from m_wc_loan l "
                        + getClientOfficeJoinCondition("l") + " where l.id = ?";
            }
            case LOAN_PRODUCT, SAVINGS_PRODUCT, SHARE_PRODUCT, WC_LOAN_PRODUCT -> {
                params.add(appTableId);
                yield "select null as officeId, null as groupId, null as clientId, null as savingsId, null as loanId, null as transactionId, p.id as entityId from "
                        + entityTable.getName() + " as p WHERE p.id = ?";
            }
        };
    }

    public String getOfficeJoinCondition(String joinTableAlias) {
        return " join m_office o on o.id = " + joinTableAlias + ".office_id and o.hierarchy like ? ";
    }

    public String getGroupOfficeJoinCondition(String appTableAlias) {
        return " join m_group g on g.id = " + appTableAlias + ".group_id " + getOfficeJoinCondition("g");
    }

    public String getClientOfficeJoinCondition(String appTableAlias) {
        return " join m_client c on c.id = " + appTableAlias + ".client_id " + getOfficeJoinCondition("c");
    }

    private PlatformApiDataValidationException invalidOrderException(final String value) {
        return new PlatformApiDataValidationException("error.msg.datatables.orderby.invalid", "Invalid order by parameter: " + value,
                List.of(ApiParameterError.parameterError("error.msg.datatables.orderby.invalid", "Invalid order by parameter: " + value,
                        "order", (Object) value)));
    }

    private String unescapeQuotedIdentifier(final String raw, final char quoteChar) {
        final String doubled = "" + quoteChar + quoteChar;
        return raw.replace(doubled, String.valueOf(quoteChar));
    }

    /**
     * Finds the index of the closing quote matching the opening quote at index 0, honoring the SQL-standard
     * doubled-quote escape (e.g. {@code "a""b"} represents the identifier {@code a"b}). Returns -1 if unterminated.
     */
    private int findClosingQuote(final String input, final char quoteChar) {
        int i = 1;
        while (i < input.length()) {
            if (input.charAt(i) == quoteChar) {
                if (i + 1 < input.length() && input.charAt(i + 1) == quoteChar) {
                    i += 2; // escaped quote inside identifier, keep scanning
                    continue;
                }
                return i;
            }
            i++;
        }
        return -1;
    }

    private static Configuration quotedConfiguration(final SQLTemplates templates) {
        final Configuration configuration = new Configuration(templates);
        configuration.setExceptionTranslator(new SpringExceptionTranslator());
        return configuration;
    }

    private static String escapeDelimiter(final String name, final String delimiter) {
        return name.replace(delimiter, delimiter + delimiter);
    }

    private Optional<OrderSpecifier<String>> orderBy(final String order, final List<ResultsetColumnHeaderData> columnHeaders,
            final String delimiter) {
        if (StringUtils.isBlank(order)) {
            return Optional.empty();
        }
        final String trimmedOrder = order.trim();
        if (trimmedOrder.isEmpty()) {
            return Optional.empty();
        }

        final String columnName;
        final String remainder;

        final char firstChar = trimmedOrder.charAt(0);
        if (firstChar == DOUBLE_QUOTE || firstChar == BACKTICK) {
            final int closingIndex = findClosingQuote(trimmedOrder, firstChar);
            if (closingIndex < 0) {
                throw invalidOrderException(order);
            }
            columnName = unescapeQuotedIdentifier(trimmedOrder.substring(1, closingIndex), firstChar);
            remainder = trimmedOrder.substring(closingIndex + 1).trim();
        } else {
            final int spaceIndex = trimmedOrder.indexOf(' ');
            if (spaceIndex < 0) {
                columnName = trimmedOrder;
                remainder = "";
            } else {
                columnName = trimmedOrder.substring(0, spaceIndex).trim();
                remainder = trimmedOrder.substring(spaceIndex + 1).trim();
            }
        }

        if (columnHeaders.stream().noneMatch(header -> columnName.equals(header.getColumnName()))) {
            throw invalidOrderException(order);
        }

        final String direction = remainder.toUpperCase(Locale.ROOT);
        if (StringUtils.isNotBlank(direction)
                && (!StringUtils.isAsciiPrintable(remainder) || !ALLOWED_SORT_DIRECTIONS.contains(direction))) {
            throw invalidOrderException(order);
        }
        final StringPath column = Expressions.stringPath(escapeDelimiter(columnName, delimiter));
        return Optional.of("DESC".equals(direction) ? column.desc() : column.asc());
    }

    public GenericResultsetData retrieveDataTableGenericResultSet(final EntityTables entityTable, final String dataTableName,
            final Long appTableId, final String order, final Long id) {
        final List<ResultsetColumnHeaderData> columnHeaders = genericDataService.fillResultsetColumnHeaders(dataTableName);
        final boolean multiRow = isMultirowDatatable(columnHeaders);
        final boolean postgres = sqlGenerator.getDialect().isPostgres();
        final String delimiter = postgres ? "\"" : "`";
        final RelationalPathBase<Object> table = new RelationalPathBase<>(Object.class, "dt", null,
                escapeDelimiter(dataTableName, delimiter));
        final NumberPath<Long> parent = Expressions.numberPath(Long.class, table, getFKField(entityTable));
        final Optional<OrderSpecifier<String>> sorting = orderBy(order, columnHeaders, delimiter);

        final SqlRowSet rows = jdbcTemplate.execute((ConnectionCallback<SqlRowSet>) connection -> {
            final SQLQuery<?> query = new SQLQuery<Void>(connection, postgres ? POSTGRESQL : MYSQL).select(Wildcard.all).from(table)
                    .where(appTableId == null ? Expressions.predicate(Ops.EQ, parent, Null.CONSTANT) : parent.eq(appTableId));
            if (multiRow && id != null) {
                query.where(Expressions.numberPath(Long.class, table, TABLE_FIELD_ID).eq(id));
            }
            sorting.ifPresent(query::orderBy);
            try (ResultSet result = query.getResults()) {
                return new SqlRowSetResultSetExtractor().extractData(result);
            }
        });
        return new GenericResultsetData(columnHeaders, GenericDataServiceImpl.fillResultsetRowData(rows, columnHeaders));
    }

    private boolean isRegisteredDataTable(final String datatable) {
        final String sql = "SELECT COUNT(application_table_name) FROM " + TABLE_REGISTERED_TABLE + " WHERE registered_table_name = ?";
        final Integer count = jdbcTemplate.queryForObject(sql, Integer.class, datatable);
        return count != null && count > 0;
    }

    public void handleDataIntegrityIssues(String dataTableName, Long appTableId, final Throwable realCause, final Exception e) {
        String msgCode = "error.msg.datatable";
        String msg = "Unknown data integrity issue with datatable `" + dataTableName + "`";
        String param = null;
        Object[] msgArgs;
        final Throwable cause = e.getCause();
        if ((realCause != null && realCause.getMessage().contains("Duplicate entry"))
                || (cause != null && cause.getMessage().contains("Duplicate entry"))) {
            msgCode += ".entry.duplicate";
            param = API_PARAM_DATATABLE_NAME;
            if (appTableId == null) {
                msg = "Datatable `" + dataTableName + "` is already registered against an application table.";
                msgArgs = new Object[] { dataTableName, e };
            } else {
                msg = "An entry already exists for datatable `" + dataTableName + "` and application table with identifier `" + appTableId
                        + "`.";
                msgArgs = new Object[] { dataTableName, appTableId, e };
            }
        } else if ((realCause != null && realCause.getMessage().contains("doesn't have a default value"))
                || (cause != null && cause.getMessage().contains("doesn't have a default value"))) {
            msgCode += ".no.value.provided.for.required.fields";
            msg = "No values provided for the datatable `" + dataTableName + "` and application table with identifier `" + appTableId
                    + "`.";
            param = API_PARAM_DATATABLE_NAME;
            msgArgs = new Object[] { dataTableName, appTableId, e };
        } else {
            msgCode += ".unknown.data.integrity.issue";
            msgArgs = new Object[] { dataTableName, e };
        }
        log.error("Error occurred.", e);
        throw ErrorHandler.getMappable(e, msgCode, msg, param, msgArgs);
    }
}
