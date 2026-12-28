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
import jakarta.ws.rs.core.StreamingOutput;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.dataqueries.data.ReportParameterData;
import org.apache.fineract.infrastructure.dataqueries.data.ReportParameterJoinData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetRowData;
import org.apache.fineract.infrastructure.dataqueries.domain.ReportType;
import org.apache.fineract.infrastructure.dataqueries.exception.ReportNotFoundException;
import org.apache.fineract.infrastructure.report.service.ReportParameterTypeResolver;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlInjectionPreventerService;
import org.apache.fineract.infrastructure.security.utils.LogParameterEscapeUtil;
import org.apache.fineract.query.QStretchyReport;
import org.apache.fineract.useradministration.domain.AppUser;
import org.openpdf.text.Document;
import org.openpdf.text.PageSize;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class ReadReportingServiceImpl implements ReadReportingService {

    /**
     * Server-controlled placeholders resolved from the authenticated session. These are never user-supplied and must be
     * substituted as plain strings before building the prepared statement. They must NOT become {@code ?} bind
     * variables.
     */
    private static final Set<String> SERVER_PARAMS = Set.of("currentUserHierarchy", "currentUserId", "currentDate");

    /** Matches any {@code ${placeholderName}} token in a report SQL template. */
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$\\{([^}]+)\\}");

    /** A plain integer with no leading zeros, so identifiers like {@code 000123} stay strings. */
    private static final Pattern UNTYPED_INTEGER = Pattern.compile("-?(0|[1-9]\\d*)");

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final GenericDataService genericDataService;
    private final SqlInjectionPreventerService sqlInjectionPreventerService;
    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final FineractProperties fineractProperties;
    private final ReportParameterTypeResolver reportParameterTypeResolver;
    private final SQLQueryFactory queryFactory;

    @Override
    public StreamingOutput retrieveReportCSV(final String name, final String type, final Map<String, String> queryParams) {
        return out -> {
            try {
                final GenericResultsetData result = retrieveGenericResultset(name, type, queryParams);
                generateCsvFileBuffer(result, out);
            } catch (final Exception e) {
                throw ErrorHandler.getMappable(e);
            }
        };
    }

    private void generateCsvFileBuffer(final GenericResultsetData result, OutputStream out) throws IOException {
        try (CSVPrinter printer = new CSVPrinter(new OutputStreamWriter(out, StandardCharsets.UTF_8), CSVFormat.EXCEL)) {
            final List<ResultsetColumnHeaderData> columnHeaders = result.getColumnHeaders();
            final List<ResultsetRowData> data = result.getData();
            final List<String> header = new ArrayList<>();
            for (final ResultsetColumnHeaderData columnHeader : columnHeaders) {
                header.add(columnHeader.getColumnName());
            }
            printer.printRecord(header);
            for (final ResultsetRowData row : data) {
                printer.printRecord(row.getRow());
            }
        }
    }

    @Override
    public GenericResultsetData retrieveGenericResultset(final String name, final String type, final Map<String, String> queryParams) {

        final long startTime = System.currentTimeMillis();
        if (log.isDebugEnabled()) {
            log.debug("STARTING REPORT: {}   Type: {}", LogParameterEscapeUtil.escapeLogParameter(name),
                    LogParameterEscapeUtil.escapeLogParameter(type));
        }

        final PreparedQuery preparedQuery = getSQLtoRun(name, type, queryParams);

        final GenericResultsetData result = this.genericDataService.fillGenericResultSet(preparedQuery.sql(),
                preparedQuery.params().toArray());

        final long elapsed = System.currentTimeMillis() - startTime;
        if (log.isDebugEnabled()) {
            log.debug("FINISHING Report/Request Name: {} - {}     Elapsed Time: {}", LogParameterEscapeUtil.escapeLogParameter(name),
                    type.replaceAll("[\n\r\t]", "_"), elapsed);
        }
        return result;
    }

    private Object castParamValue(String value, String formatType) {
        if (value == null) {
            return null;
        }
        if ("NUMBER".equalsIgnoreCase(formatType) || "INTEGER".equalsIgnoreCase(formatType)) {
            try {
                if (value.contains(".")) {
                    return new BigDecimal(value);
                }
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                throw new PlatformDataIntegrityException("error.msg.report.invalid.numeric.parameter",
                        "Parameter value '" + value + "' is not a valid number", e);
            }
        }
        if ("DATE".equalsIgnoreCase(formatType)) {
            return java.sql.Date.valueOf(value);
        }
        // No declared format type — typically an office/product-cascaded lookup parameter
        // substituted into another report's SQL (e.g. ${officeId} inside loanOfficerIdSelectAll).
        // Bind a plain integer as a number so strict engines compare correctly; Postgres, unlike
        // MySQL, rejects "bigint = varchar". Everything else (currency codes, ids with leading
        // zeros, free text) stays a string.
        if ((formatType == null || formatType.isBlank()) && UNTYPED_INTEGER.matcher(value).matches()) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                return value;
            }
        }
        return value;
    }

    private PreparedQuery buildPreparedQuery(final String name, final Map<String, String> queryParams, final String sql,
            final Map<String, String> paramFormatTypes) {
        final List<Object> paramValues = new ArrayList<>();
        final Matcher matcher = PLACEHOLDER_PATTERN.matcher(sql);
        final StringBuilder preparedSql = new StringBuilder();
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();

        while (matcher.find()) {
            final String paramName = matcher.group(1);
            if (SERVER_PARAMS.contains(paramName)) {
                matcher.appendReplacement(preparedSql, Matcher.quoteReplacement(matcher.group(0)));
            } else if (queryParams.containsKey(paramName)) {
                matcher.appendReplacement(preparedSql, "?");
                paramValues.add(castParamValue(queryParams.get(paramName), paramFormatTypes.get(paramName)));
            } else {
                matcher.appendReplacement(preparedSql, Matcher.quoteReplacement(matcher.group(0)));
                log.warn("Report '{}' contains placeholder '{}' with no matching parameter", name, paramName);
                dataValidationErrors.add(ApiParameterError.parameterError("error.msg.report.missing.parameter",
                        "The parameter '" + paramName + "' is required.", paramName));
            }
        }

        if (!dataValidationErrors.isEmpty()) {
            throw new org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException(dataValidationErrors);
        }

        matcher.appendTail(preparedSql);
        return new PreparedQuery(preparedSql.toString(), paramValues);
    }

    /**
     * Builds a {@link PreparedQuery} from the stored report SQL template.
     *
     * <p>
     * Processing order:
     * <ol>
     * <li>Server-controlled placeholders ({@code ${currentUserHierarchy}}, {@code ${currentUserId}},
     * {@code ${currentDate}}) are resolved from the authenticated session and substituted as plain strings — they are
     * not user input.</li>
     * <li>SQL function aliases ({@code NOW()}, {@code curdate()}, {@code CURRENT_DATE}) are replaced with tenant-aware
     * equivalents.</li>
     * <li>Remaining {@code ${...}} placeholders (user-supplied report parameters) are replaced with {@code ?} bind
     * variables left-to-right via a single regex pass. Values are collected in the same left-to-right order into
     * {@code paramValues} so that JDBC receives them in the correct position. User values are never concatenated into
     * the SQL string.</li>
     * </ol>
     */
    private PreparedQuery getSQLtoRun(final String name, final String type, final Map<String, String> queryParams) {

        final Map<String, String> paramFormatTypes = this.reportParameterTypeResolver.loadParamFormatTypes(name);
        String sql = getSql(name, type);

        // Step 1 — resolve server-controlled placeholders as plain strings (not user input)
        final AppUser currentUser = this.context.authenticatedUser();
        sql = this.genericDataService.replace(sql, "${currentUserHierarchy}", currentUser.getOffice().getHierarchy());
        sql = this.genericDataService.replace(sql, "${currentUserId}", currentUser.getId().toString());
        sql = this.genericDataService.replace(sql, "${currentDate}", sqlGenerator.currentBusinessDate());

        // Step 2 — replace SQL function aliases with tenant-aware equivalents (case-insensitive, literal match)
        // NOW() is resolved from the business date, like curdate() and CURRENT_DATE below it: a report that uses
        // more than one of them asks for today more than once and has to be answered from one day. See FINERACT-3426.
        sql = Pattern.compile(Pattern.quote("NOW()"), Pattern.CASE_INSENSITIVE).matcher(sql)
                .replaceAll(Matcher.quoteReplacement(sqlGenerator.currentBusinessDateTime()));
        sql = Pattern.compile(Pattern.quote("curdate()"), Pattern.CASE_INSENSITIVE).matcher(sql)
                .replaceAll(Matcher.quoteReplacement(sqlGenerator.currentBusinessDate()));
        sql = Pattern.compile(Pattern.quote("CURRENT_DATE"), Pattern.CASE_INSENSITIVE).matcher(sql)
                .replaceAll(Matcher.quoteReplacement(sqlGenerator.currentBusinessDate()));

        // Step 2.5a — display-literal substitution for date/number params only
        // Substitute as plain string to preserve varchar return type expected by callers
        for (Map.Entry<String, String> entry : queryParams.entrySet()) {
            String paramName = entry.getKey().startsWith("${") ? entry.getKey().substring(2, entry.getKey().length() - 1) : entry.getKey();
            String formatType = paramFormatTypes.get(paramName);
            String displayPattern = "'\\$\\{" + Pattern.quote(paramName) + "\\}'(\\s+AS\\s+)";
            if (sql.matches("(?s).*" + displayPattern + ".*")) {
                if (formatType == null || (!formatType.equalsIgnoreCase("number") && !formatType.equalsIgnoreCase("integer")
                        && !formatType.equalsIgnoreCase("date"))) {
                    throw new InputValidationException("Parameter '%s' of type '%s' cannot be used in display-literal position"
                            .formatted(paramName, formatType != null ? formatType : "unregistered"));
                }
                // Substitute as string literal — preserves varchar return type
                sql = sql.replaceAll(displayPattern, "'" + Matcher.quoteReplacement(entry.getValue()) + "'$1");
            }
        }

        // Step 2.5b — strip remaining quotes around filter placeholders
        sql = sql.replaceAll("'(\\$\\{\\w+})'", "$1");
        sql = sql.replaceAll("\"(\\$\\{\\w+})\"", "$1");
        sql = sql.replaceAll("\"(-?\\d+)\"", "$1");

        // Step 3 — normalise queryParams keys from "${paramName}" to "paramName" for buildPreparedQuery
        final Map<String, String> normalisedParams = new HashMap<>();
        for (Map.Entry<String, String> entry : queryParams.entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("${") && key.endsWith("}")) {
                key = key.substring(2, key.length() - 1);
            }
            normalisedParams.put(key, entry.getValue());
        }

        return buildPreparedQuery(name, normalisedParams, sql, paramFormatTypes);
    }

    private String getSql(final String name, final String type) {
        if (name == null || type == null) {
            throw new IllegalArgumentException("Report name and type cannot be null");
        }

        // Validate report type against whitelist - this prevents SQL injection in table names
        if (!ReportType.isValidType(type)) {
            throw new IllegalArgumentException("Invalid report type provided");
        }

        final ReportType reportType = ReportType.fromValue(type);
        final String quotedTableName = getQuotedTableName(reportType);
        final String quotedColumnSqlName = getQuotedColumnName(reportType, "_sql");
        final String quotedColumnNameName = getQuotedColumnName(reportType, "_name");

        // Use parameterized query with validated and quoted identifiers to prevent SQL injection
        final String inputSql = "SELECT " + quotedColumnSqlName + " AS the_sql FROM " + quotedTableName + " WHERE " + quotedColumnNameName
                + " = ?";

        final String inputSqlWrapped = this.genericDataService.wrapSQL(inputSql);

        // Use parameterized query - name parameter is safely handled by JDBC
        final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(inputSqlWrapped, name);

        if (rs.next() && rs.getString("the_sql") != null) {
            return rs.getString("the_sql");
        }
        throw new ReportNotFoundException(name);
    }

    /**
     * Gets the properly quoted table name for the given report type. This method ensures SQL injection prevention by
     * using only validated enum values.
     */
    private String getQuotedTableName(ReportType reportType) {
        String tableName = "stretchy_" + reportType.getValue();
        return sqlInjectionPreventerService.quoteIdentifier(tableName);
    }

    /**
     * Gets the properly quoted column name by combining the report type prefix with a suffix. This method ensures SQL
     * injection prevention by using only validated enum values and safely constructing the full column name before
     * quoting.
     *
     * @param reportType
     *            the validated report type
     * @param suffix
     *            the column name suffix (e.g., "_sql", "_name")
     * @return the properly quoted full column name
     */
    private String getQuotedColumnName(ReportType reportType, String suffix) {
        String fullColumnName = reportType.getValue() + suffix;
        return sqlInjectionPreventerService.quoteIdentifier(fullColumnName);
    }

    @Override
    @Transactional(readOnly = true)
    public String getReportType(final String reportName, final boolean isParameterType) {
        if (isParameterType) {
            return "Table";
        }

        final QStretchyReport report = new QStretchyReport("report");
        final String reportType = this.queryFactory.select(report.reportType.coalesce("")).from(report)
                .where(report.reportName.eq(reportName)).fetchFirst();
        if (reportType == null) {
            throw new ReportNotFoundException(reportName);
        }
        return reportType;
    }

    @Override
    public String retrieveReportPDF(final String reportName, final String type, final Map<String, String> queryParams) {

        final Path fileLocation = Path.of(fineractProperties.getContent().getFilesystem().getRootFolder());
        if (!Files.isDirectory(fileLocation)) {
            try {
                Files.createDirectories(fileLocation);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        final Path generatePdf = fileLocation.resolve(reportName + ".pdf");

        try {
            final GenericResultsetData result = retrieveGenericResultset(reportName, type, queryParams);

            final List<ResultsetColumnHeaderData> columnHeaders = result.getColumnHeaders();
            final List<ResultsetRowData> data = result.getData();

            log.debug("NO. of Columns: {}", columnHeaders.size());
            final Integer chSize = columnHeaders.size();

            final Document document = new Document(PageSize.B0.rotate());

            // Validate filename characters and use Path.of() for safe handling
            if (!reportName.matches("^[a-zA-Z0-9_.-]+$")) {
                throw new IllegalArgumentException("Invalid report name format");
            }
            Path validatedPath = Path.of(fileLocation.toString(), reportName + ".pdf").normalize();
            if (!validatedPath.startsWith(fileLocation)) {
                throw new IllegalArgumentException("Path traversal attempt detected");
            }
            log.debug("NO. of Rows: {}", data.size());

            try (OutputStream pdfOutputStream = Files.newOutputStream(validatedPath)) {
                PdfWriter.getInstance(document, pdfOutputStream);
                document.open();

                final PdfPTable table = new PdfPTable(chSize);
                table.setWidthPercentage(100);

                for (List<String> cells : buildReportCellRows(columnHeaders, data)) {
                    for (String cell : cells) {
                        table.addCell(cell);
                    }
                    // Completing every row, rather than once at the end, keeps a row of the wrong width from
                    // borrowing cells from the row after it and dragging the rest of the table out of alignment.
                    table.completeRow();
                }

                document.add(table);
                document.close();
            }
            return generatePdf.toString();
        } catch (final Exception e) {
            log.error("error.msg.reporting.error:", e);
            throw ErrorHandler.getMappable(e);
        }
    }

    /**
     * Flattens a result set into the rows of cell text a PDF table is built from: the column headings first, then one
     * list per data row.
     *
     * <p>
     * Two things here are deliberate. Values arrive straight from {@code ResultSet#getObject}, so a cell holds whatever
     * JDBC type the column has - {@code Integer}, {@code BigDecimal}, {@code Boolean}, {@code LocalDate} and so on -
     * and only a text column is ever actually a {@code String}. Each value is therefore rendered rather than cast,
     * which would fail for nearly every report.
     *
     * <p>
     * A NULL becomes an empty cell rather than no cell at all. Contributing nothing would pull every later value in the
     * row one column to the left, which is worse than an exception: the document still looks well formed while
     * reporting figures under the wrong headings.
     *
     * <p>
     * Every returned row therefore has exactly as many entries as the row it came from.
     */
    List<List<String>> buildReportCellRows(final List<ResultsetColumnHeaderData> columnHeaders, final List<ResultsetRowData> data) {
        final List<List<String>> cellRows = new ArrayList<>();

        final List<String> headerRow = new ArrayList<>();
        for (final ResultsetColumnHeaderData columnHeader : columnHeaders) {
            headerRow.add(columnHeader.getColumnName());
        }
        cellRows.add(headerRow);

        for (final ResultsetRowData element : data) {
            final List<String> cells = new ArrayList<>();
            for (final Object value : element.getRow()) {
                cells.add(value == null ? "" : String.valueOf(value));
            }
            cellRows.add(cells);
        }

        return cellRows;
    }

    @Override
    public ReportData retrieveReport(final Long id) {
        final Collection<ReportData> reports = retrieveReports(id);

        for (final ReportData report : reports) {
            return report;
        }
        return null;
    }

    @Override
    public Collection<ReportData> retrieveReportList() {
        return retrieveReports(null);
    }

    private Collection<ReportData> retrieveReports(final Long id) {

        final ReportParameterJoinMapper rm = new ReportParameterJoinMapper();

        final String sql = rm.schema(id);

        final Collection<ReportParameterJoinData> rpJoins = this.jdbcTemplate.query(sql, rm,
                id != null ? new Object[] { id } : new Object[] {});

        final Collection<ReportData> reportList = new ArrayList<>();
        if (rpJoins == null || rpJoins.size() == 0) {
            return reportList;
        }

        Collection<ReportParameterData> reportParameters = null;

        Long reportId = null;
        String reportName = null;
        String reportType = null;
        String reportSubType = null;
        String reportCategory = null;
        String description = null;
        Boolean coreReport = null;
        Boolean useReport = null;
        String reportSql = null;

        Long prevReportId = -1234L;
        Boolean firstReport = true;
        for (final ReportParameterJoinData rpJoin : rpJoins) {

            if (rpJoin.getReportId().equals(prevReportId)) {
                // more than one parameter for report
                if (reportParameters == null) {
                    reportParameters = new ArrayList<>();
                }
                reportParameters.add(new ReportParameterData(rpJoin.getReportParameterId(), rpJoin.getParameterId(),
                        rpJoin.getReportParameterName(), rpJoin.getParameterName()));

            } else {
                if (firstReport) {
                    firstReport = false;
                } else {
                    // write report entry
                    reportList.add(new ReportData(reportId, reportName, reportType, reportSubType, reportCategory, description, reportSql,
                            coreReport, useReport, reportParameters));
                }

                prevReportId = rpJoin.getReportId();

                reportId = rpJoin.getReportId();
                reportName = rpJoin.getReportName();
                reportType = rpJoin.getReportType();
                reportSubType = rpJoin.getReportSubType();
                reportCategory = rpJoin.getReportCategory();
                description = rpJoin.getDescription();
                reportSql = rpJoin.getReportSql();
                coreReport = rpJoin.getCoreReport();
                useReport = rpJoin.getUseReport();

                if (rpJoin.getReportParameterId() != null) {
                    // report has at least one parameter
                    reportParameters = new ArrayList<>();
                    reportParameters.add(new ReportParameterData(rpJoin.getReportParameterId(), rpJoin.getParameterId(),
                            rpJoin.getReportParameterName(), rpJoin.getParameterName()));
                } else {
                    reportParameters = null;
                }
            }

        }
        // write last report
        reportList.add(new ReportData(reportId, reportName, reportType, reportSubType, reportCategory, description, reportSql, coreReport,
                useReport, reportParameters));

        return reportList;
    }

    @Override
    public Collection<ReportParameterData> getAllowedParameters() {
        final ReportParameterMapper rm = new ReportParameterMapper();
        final String sql = rm.schema();
        final Collection<ReportParameterData> parameters = this.jdbcTemplate.query(sql, rm);
        return parameters;
    }

    private static final class ReportParameterJoinMapper implements RowMapper<ReportParameterJoinData> {

        private String schema(final Long reportId) {

            String sql = "select r.id as reportId, r.report_name as reportName, r.report_type as reportType, "
                    + " r.report_subtype as reportSubType, r.report_category as reportCategory, r.description, r.core_report as coreReport, r.use_report as useReport, "
                    + " rp.id as reportParameterId, rp.parameter_id as parameterId, rp.report_parameter_name as reportParameterName, p.parameter_name as parameterName";

            if (reportId != null) {
                sql += ", r.report_sql as reportSql ";
            }

            sql += " from stretchy_report r" + " left join stretchy_report_parameter rp on rp.report_id = r.id"
                    + " left join stretchy_parameter p on p.id = rp.parameter_id";
            if (reportId != null) {
                sql += " where r.id = ?";
            } else {
                sql += " order by r.id, rp.parameter_id";
            }

            return sql;

            /*
             * used to only return reports that the use can run as done in report UI but not necessary as there is a
             * read_report permission which should give user access to look all reports + " where exists" +
             * " (select 'f'" + " from m_appuser_role ur " + " join m_role r on r.id = ur.role_id" +
             * " left join m_role_permission rp on rp.role_id = r.id" +
             * " left join m_permission p on p.id = rp.permission_id" + " where ur.appuser_id = " + userId +
             * " and (p.code in ('ALL_FUNCTIONS', 'ALL_FUNCTIONS_READ') or p.code = concat('READ_', r.report_name))) " ;
             */
        }

        @Override
        public ReportParameterJoinData mapRow(final ResultSet rs, final int rowNum) throws SQLException {
            final Long reportId = rs.getLong("reportId");
            final String reportName = rs.getString("reportName");
            final String reportType = rs.getString("reportType");
            final String reportSubType = rs.getString("reportSubType");
            final String reportCategory = rs.getString("reportCategory");
            final String description = rs.getString("description");
            final Boolean coreReport = rs.getBoolean("coreReport");
            final Boolean useReport = rs.getBoolean("useReport");

            String reportSql;
            // reportSql might not be on the select list of columns
            try {
                reportSql = rs.getString("reportSql");
            } catch (final SQLException e) {
                reportSql = null;
            }

            final Long reportParameterId = JdbcSupport.getLong(rs, "reportParameterId");
            final Long parameterId = JdbcSupport.getLong(rs, "parameterId");
            final String reportParameterName = rs.getString("reportParameterName");
            final String parameterName = rs.getString("parameterName");

            return new ReportParameterJoinData(reportId, reportName, reportType, reportSubType, reportCategory, description, reportSql,
                    coreReport, useReport, reportParameterId, parameterId, reportParameterName, parameterName);
        }
    }

    private static final class ReportParameterMapper implements RowMapper<ReportParameterData> {

        private String schema() {
            return "select p.id as id, p.parameter_name as parameterName from stretchy_parameter p where coalesce(p.special,'') != 'Y' order by p.id";
        }

        @Override
        public ReportParameterData mapRow(final ResultSet rs, final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final String parameterName = rs.getString("parameterName");

            return new ReportParameterData(id, null, null, parameterName);
        }
    }

    @Override
    public GenericResultsetData retrieveGenericResultSetForSmsEmailCampaign(String name, String type, Map<String, String> queryParams) {
        final long startTime = System.currentTimeMillis();
        log.debug("STARTING REPORT: {}   Type: {}", name, type);

        final PreparedQuery preparedQuery = sqlToRunForSmsEmailCampaign(name, type, queryParams);

        final GenericResultsetData result = this.genericDataService.fillGenericResultSet(preparedQuery.sql(),
                preparedQuery.params().toArray());

        final long elapsed = System.currentTimeMillis() - startTime;
        log.debug("FINISHING Report/Request Name: {} - {}     Elapsed Time: {}", name, type, elapsed);
        return result;
    }

    /**
     * Builds a {@link PreparedQuery} for SMS/email campaign reports. Security context is not available in this path
     * (called from background jobs), so server-controlled placeholders are not resolved here. User-supplied parameters
     * are bound as {@code ?} variables — never concatenated into the SQL string.
     */
    private PreparedQuery sqlToRunForSmsEmailCampaign(final String name, final String type, final Map<String, String> queryParams) {
        final Map<String, String> paramFormatTypes = this.reportParameterTypeResolver.loadParamFormatTypes(name);
        String sql = getSql(name, type);

        sql = sql.replaceAll("'(\\$\\{[^}]+\\})'", "$1");
        sql = sql.replaceAll("\"(\\$\\{[^}]+\\})\"", "$1");
        sql = sql.replaceAll("\"(-?\\d+)\"", "$1");

        return buildPreparedQuery(name, queryParams, sql, paramFormatTypes);
    }

    @Override
    public ByteArrayOutputStream generatePentahoReportAsOutputStream(final String reportName, final String outputTypeParam,
            final Map<String, String> queryParams, final Locale locale, final AppUser runReportAsUser, final StringBuilder errorLog) {
        // This complete implementation should be moved to Pentaho Report
        // Service
        /*
         * String outputType = "HTML"; if (StringUtils.isNotBlank(outputTypeParam)) { outputType = outputTypeParam; }
         *
         * if (!(outputType.equalsIgnoreCase("HTML") || outputType.equalsIgnoreCase("PDF") ||
         * outputType.equalsIgnoreCase("XLS") || outputType .equalsIgnoreCase("CSV"))) { throw new
         * PlatformDataIntegrityException("error.msg.invalid.outputType", "No matching Output Type: " + outputType); }
         *
         * if (this.noPentaho) { throw new PlatformDataIntegrityException("error.msg.no.pentaho",
         * "Pentaho is not enabled", "Pentaho is not enabled"); }
         *
         * final String reportPath = FileSystemContentRepository.FINERACT_BASE_DIR + File.separator + "pentahoReports" +
         * File.separator + reportName + ".prpt"; LOG.info("Report path: {}", reportPath);
         *
         * // load report definition final ResourceManager manager = new ResourceManager(); manager.registerDefaults();
         * Resource res;
         *
         * try { res = manager.createDirectly(reportPath, MasterReport.class); final MasterReport masterReport =
         * (MasterReport) res.getResource(); final DefaultReportEnvironment reportEnvironment =
         * (DefaultReportEnvironment) masterReport.getReportEnvironment();
         *
         * if (locale != null) { reportEnvironment.setLocale(locale); } addParametersToReport(masterReport, queryParams,
         * runReportAsUser, errorLog);
         *
         * final ByteArrayOutputStream baos = new ByteArrayOutputStream();
         *
         * if ("PDF".equalsIgnoreCase(outputType)) { PdfReportUtil.createPDF(masterReport, baos); return baos; }
         *
         * if ("XLS".equalsIgnoreCase(outputType)) { ExcelReportUtil.createXLS(masterReport, baos); return baos; }
         *
         * if ("CSV".equalsIgnoreCase(outputType)) { CSVReportUtil.createCSV(masterReport, baos, "UTF-8"); return baos;
         * }
         *
         * if ("HTML".equalsIgnoreCase(outputType)) { HtmlReportUtil.createStreamHTML(masterReport, baos); return baos;
         * }
         *
         * } catch (final ResourceException e) { errorLog.
         * append("ReadReportingServiceImpl.generatePentahoReportAsOutputStream method threw a Pentaho ResourceException "
         * + "exception: " + e.getMessage() + " ---------- "); throw new
         * PlatformDataIntegrityException("error.msg.reporting.error", e.getMessage()); } catch (final
         * ReportProcessingException e) { errorLog.
         * append("ReadReportingServiceImpl.generatePentahoReportAsOutputStream method threw a Pentaho ReportProcessingException "
         * + "exception: " + e.getMessage() + " ---------- "); throw new
         * PlatformDataIntegrityException("error.msg.reporting.error", e.getMessage()); } catch (final IOException e) {
         * errorLog. append("ReadReportingServiceImpl.generatePentahoReportAsOutputStream method threw an IOException "
         * + "exception: " + e.getMessage() + " ---------- "); throw new
         * PlatformDataIntegrityException("error.msg.reporting.error", e.getMessage()); }
         *
         * errorLog.
         * append("ReadReportingServiceImpl.generatePentahoReportAsOutputStream method threw a PlatformDataIntegrityException "
         * + "exception: No matching Output Type: " + outputType + " ---------- "); throw new
         * PlatformDataIntegrityException("error.msg.invalid.outputType", "No matching Output Type: " + outputType);
         *
         */
        return null;
    }
}
