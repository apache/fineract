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

import static java.lang.String.format;
import static org.apache.fineract.infrastructure.core.service.database.JdbcJavaType.DATE;
import static org.apache.fineract.infrastructure.core.service.database.JdbcJavaType.DATETIME;
import static org.apache.fineract.infrastructure.core.service.database.JdbcJavaType.TIMESTAMP;
import static org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData.DisplayType.CODELOOKUP;
import static org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData.DisplayType.DECIMAL;
import static org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData.DisplayType.INTEGER;
import static org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData.DisplayType.TIME;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.IndexDetail;
import org.apache.fineract.infrastructure.core.service.database.JdbcJavaType;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnValueData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetRowData;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableNotFoundException;
import org.jspecify.annotations.NonNull;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.jdbc.support.rowset.SqlRowSetMetaData;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class GenericDataServiceImpl implements GenericDataService {

    private final JdbcTemplate jdbcTemplate;
    private final RoutingDataSource dataSource;
    private final DatabaseIndependentQueryService databaseIndependentQueryService;
    private final DatatableKeywordGenerator datatableKeywordGenerator;
    private final DatabaseTypeResolver databaseTypeResolver;

    /**
     * Column headers read from information_schema, pg_indexes and the code tables, per tenant and table, for DISPLAY
     * only (the datatable listing and the entity templates, once per datatable). Write, validation and SQL-building
     * paths call {@link #fillResultsetColumnHeaders} and always read fresh. Datatable DDL and code value changes evict
     * on the node that made them; the platform has no cross-node cache invalidation, so the TTL bounds how stale
     * another node's display can be.
     */
    static final long COLUMN_HEADER_TTL_NANOS = TimeUnit.MINUTES.toNanos(5);
    static final int COLUMN_HEADER_CACHE_MAX_ENTRIES = 2000;

    private final ConcurrentMap<ColumnHeaderKey, CachedColumnHeaders> columnHeaderCache = new ConcurrentHashMap<>();
    // Bumped by every eviction. Each entry keeps the generation its read started in and is served only while that is
    // still
    // the current one, so an entry put after an eviction it overlapped is never returned, whatever order the put lands
    // in.
    private final AtomicLong columnHeaderGeneration = new AtomicLong();

    // Package-private for tests: the clock the TTL is measured with.
    LongSupplier nanoClock = System::nanoTime;

    private record ColumnHeaderKey(Long tenantId, String tableName) {
    }

    private record CachedColumnHeaders(List<ResultsetColumnHeaderData> headers, long loadedAtNanos, long generation) {
    }

    @Override
    public GenericResultsetData fillGenericResultSet(final String sql) {
        try {
            final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql); // NOSONAR

            final List<ResultsetColumnHeaderData> columnHeaders = new ArrayList<>();

            final SqlRowSetMetaData rsmd = rs.getMetaData();
            for (int i = 0; i < rsmd.getColumnCount(); i++) {
                final String columnName = rsmd.getColumnLabel(i + 1);
                final String columnType = rsmd.getColumnTypeName(i + 1);

                final ResultsetColumnHeaderData columnHeader = ResultsetColumnHeaderData.basic(columnName, columnType,
                        databaseTypeResolver.databaseType());
                columnHeaders.add(columnHeader);
            }

            final List<ResultsetRowData> resultsetDataRows = fillResultsetRowData(rs, columnHeaders);

            return new GenericResultsetData(columnHeaders, resultsetDataRows);
        } catch (DataAccessException e) {
            log.error("Reporting error: {}", e.getMessage());
            throw ErrorHandler.getMappable(e, "error.msg.report.unknown.data.integrity.issue", e.getClass().getName(), null, e);
        }
    }

    @Override
    public GenericResultsetData fillGenericResultSet(final String sql, final Object... args) {
        try {
            final SqlRowSet rs = this.jdbcTemplate.queryForRowSet(sql, args);

            final List<ResultsetColumnHeaderData> columnHeaders = new ArrayList<>();

            final SqlRowSetMetaData rsmd = rs.getMetaData();
            for (int i = 0; i < rsmd.getColumnCount(); i++) {
                final String columnName = rsmd.getColumnLabel(i + 1);
                final String columnType = rsmd.getColumnTypeName(i + 1);

                final ResultsetColumnHeaderData columnHeader = ResultsetColumnHeaderData.basic(columnName, columnType,
                        databaseTypeResolver.databaseType());
                columnHeaders.add(columnHeader);
            }

            final List<ResultsetRowData> resultsetDataRows = fillResultsetRowData(rs, columnHeaders);

            return new GenericResultsetData(columnHeaders, resultsetDataRows);
        } catch (DataAccessException e) {
            log.error("Reporting error: {}", e.getMessage());
            throw ErrorHandler.getMappable(e, "error.msg.report.unknown.data.integrity.issue", e.getClass().getName(), null, e);
        }
    }

    @Override
    public List<ResultsetColumnHeaderData> fillResultsetColumnHeaders(final String tableName) {
        return readResultsetColumnHeaders(tableName);
    }

    @Override
    public List<ResultsetColumnHeaderData> fillResultsetColumnHeadersForDisplay(final String tableName) {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        if (tenant == null || tableName == null) {
            return readResultsetColumnHeaders(tableName);
        }
        final ColumnHeaderKey key = new ColumnHeaderKey(tenant.getId(), tableName);
        final long now = nanoClock.getAsLong();
        final CachedColumnHeaders cached = columnHeaderCache.get(key);
        if (cached != null && cached.generation() == columnHeaderGeneration.get()
                && now - cached.loadedAtNanos() < COLUMN_HEADER_TTL_NANOS) {
            // callers add to and remove from the list they get, so each one gets its own copy
            return new ArrayList<>(cached.headers());
        }
        final long generation = columnHeaderGeneration.get();
        final List<ResultsetColumnHeaderData> headers = readResultsetColumnHeaders(tableName);
        if (columnHeaderCache.size() >= COLUMN_HEADER_CACHE_MAX_ENTRIES) {
            final long current = columnHeaderGeneration.get();
            columnHeaderCache.values()
                    .removeIf(entry -> entry.generation() != current || now - entry.loadedAtNanos() >= COLUMN_HEADER_TTL_NANOS);
            if (columnHeaderCache.size() >= COLUMN_HEADER_CACHE_MAX_ENTRIES) {
                columnHeaderCache.clear();
            }
        }
        // Even if an eviction lands between the read and this put, the entry carries the older generation and is never
        // served.
        columnHeaderCache.put(key, new CachedColumnHeaders(List.copyOf(headers), now, generation));
        return new ArrayList<>(headers);
    }

    @Override
    public void evictColumnHeaders(final String tableName) {
        if (tableName != null) {
            columnHeaderGeneration.incrementAndGet();
            columnHeaderCache.keySet().removeIf(key -> key.tableName().equalsIgnoreCase(tableName));
        }
    }

    @Override
    public void evictAll() {
        columnHeaderGeneration.incrementAndGet();
        columnHeaderCache.clear();
    }

    private List<ResultsetColumnHeaderData> readResultsetColumnHeaders(final String tableName) {
        final SqlRowSet columnDefinitions = getTableMetaData(tableName);
        final List<IndexDetail> indexDefinitions = getDatatableIndexData(tableName);

        DatabaseType dialect = databaseTypeResolver.databaseType();
        final List<ResultsetColumnHeaderData> columnHeaders = new ArrayList<>();

        columnDefinitions.beforeFirst();
        while (columnDefinitions.next()) {
            final String columnName = columnDefinitions.getString(1);
            final String isNullable = columnDefinitions.getString(2);
            final String isPrimaryKey = columnDefinitions.getString(5);
            final String columnType = columnDefinitions.getString(3);
            final Long columnLength = columnDefinitions.getLong(4);

            final boolean columnNullable = "YES".equalsIgnoreCase(isNullable) || "TRUE".equalsIgnoreCase(isNullable);
            final boolean columnIsPrimaryKey = "PRI".equalsIgnoreCase(isPrimaryKey) || "TRUE".equalsIgnoreCase(isPrimaryKey);

            // primary keys are automatically unique
            final boolean columnIsUnique = columnIsPrimaryKey || isExplicitlyUnique(tableName, columnName, indexDefinitions);

            // primary keys and unique constrained columns are automatically indexed
            final boolean columnIsIndexed = columnIsPrimaryKey || columnIsUnique
                    || isExplicitlyIndexed(tableName, columnName, indexDefinitions);
            JdbcJavaType jdbcType = JdbcJavaType.getByTypeName(dialect, columnType, false);

            List<ResultsetColumnValueData> columnValues = new ArrayList<>();
            String codeName = null;
            final int codePosition = columnName.indexOf("_cd");
            if (codePosition > 0 && jdbcType != null && (jdbcType.isVarcharType() || jdbcType.isIntegerType())) {
                codeName = columnName.substring(0, codePosition);
                columnValues = retrieveCodeValues(codeName);
            }

            columnHeaders.add(ResultsetColumnHeaderData.detailed(columnName, columnType, columnLength, columnNullable, columnIsPrimaryKey,
                    columnValues, codeName, columnIsUnique, columnIsIndexed, dialect));
        }

        return columnHeaders;
    }

    @NonNull
    @Override
    public List<ResultsetRowData> fillResultsetRowData(final String sql, List<ResultsetColumnHeaderData> columnHeaders) {
        final SqlRowSet rs = jdbcTemplate.queryForRowSet(sql); // NOSONAR
        return fillResultsetRowData(rs, columnHeaders);
    }

    @NonNull
    @Override
    public List<ResultsetRowData> fillResultsetRowData(final String sql, List<ResultsetColumnHeaderData> columnHeaders, Object... args) {
        final SqlRowSet rs = jdbcTemplate.queryForRowSet(sql, args);
        return fillResultsetRowData(rs, columnHeaders);
    }

    @NonNull
    private static List<ResultsetRowData> fillResultsetRowData(SqlRowSet rs, List<ResultsetColumnHeaderData> columnHeaders) {
        final SqlRowSetMetaData rsmd = rs.getMetaData();
        final List<ResultsetRowData> resultsetDataRows = new ArrayList<>();
        while (rs.next()) {
            final List<Object> columnValues = new ArrayList<>();
            for (int i = 0; i < rsmd.getColumnCount(); i++) {
                final JdbcJavaType colType = columnHeaders.get(i).getColumnType();
                if (colType == DATE) {
                    Date tmpDate = (Date) rs.getObject(i + 1);
                    columnValues.add(tmpDate == null ? null : tmpDate.toLocalDate());
                } else if (colType == DATETIME || colType == TIMESTAMP) {
                    Object tmpDate = rs.getObject(i + 1);
                    columnValues.add(
                            tmpDate == null ? null : (tmpDate instanceof Timestamp ? ((Timestamp) tmpDate).toLocalDateTime() : tmpDate));
                } else {
                    columnValues.add(rs.getObject(i + 1));
                }
            }
            resultsetDataRows.add(ResultsetRowData.create(columnValues));
        }
        return resultsetDataRows;
    }

    @Override
    public String replace(final String str, final String pattern, final String replace) {
        // JPW - this replace may / may not be any better or quicker than the
        // apache stringutils equivalent. It works, but if someone shows the
        // apache one to be about the same then this can be removed.
        int s = 0;
        int e = 0;
        final StringBuilder result = new StringBuilder();

        while ((e = str.indexOf(pattern, s)) >= 0) {
            result.append(str.substring(s, e));
            result.append(replace);
            s = e + pattern.length();
        }
        result.append(str.substring(s));
        return result.toString();
    }

    @Override
    public String wrapSQL(final String sql) {
        // wrap sql to prevent JDBC sql errors, prevent malicious sql and a
        // CachedRowSetImpl bug

        // http://bugs.sun.com/bugdatabase/view_bug.do?bug_id=7046875 - prevent
        // Invalid Column Name bug in sun's CachedRowSetImpl where it doesn't
        // pick up on label names, only column names
        return "select x.* from (" + sql + ") x";
    }

    @Override
    public String generateJsonFromGenericResultsetData(final GenericResultsetData grs) {
        final StringBuilder writer = new StringBuilder();

        writer.append("[");

        final List<ResultsetColumnHeaderData> columnHeaders = grs.getColumnHeaders();

        final List<ResultsetRowData> data = grs.getData();
        List<Object> row;
        Integer rSize;
        final String doubleQuote = "\"";
        final String slashDoubleQuote = "\\\"";
        ResultsetColumnHeaderData.DisplayType colDisplayType;
        Object currVal;

        for (int i = 0; i < data.size(); i++) {
            writer.append("\n{");

            row = data.get(i).getRow();
            rSize = row.size();
            for (int j = 0; j < rSize; j++) {
                ResultsetColumnHeaderData columnHeader = columnHeaders.get(j);
                writer.append(doubleQuote + columnHeader.getColumnName() + doubleQuote + ": ");
                colDisplayType = columnHeader.getColumnDisplayType();
                final JdbcJavaType colType = columnHeader.getColumnType();
                if (colDisplayType == null) {
                    colDisplayType = ResultsetColumnHeaderData.calcColumnDisplayType(colType);
                }
                currVal = row.get(j);
                if (currVal != null && colDisplayType != null) {
                    if (colDisplayType == ResultsetColumnHeaderData.DisplayType.DATE) {
                        final LocalDate localDate = (LocalDate) currVal;
                        writer.append(format("[%d,%d,%d]", localDate.getYear(), localDate.getMonthValue(), localDate.getDayOfMonth()));
                    } else if (colDisplayType == ResultsetColumnHeaderData.DisplayType.DATETIME) {
                        final LocalDateTime localDateTime = (LocalDateTime) currVal;
                        writer.append(format("[%d,%d,%d,%d,%d,%d,%d]", localDateTime.getYear(), localDateTime.getMonthValue(),
                                localDateTime.getDayOfMonth(), localDateTime.getHour(), localDateTime.getMinute(),
                                localDateTime.getSecond(), localDateTime.getNano()));
                    } else if (colDisplayType == TIME) {
                        final LocalTime localTime = (LocalTime) currVal;
                        writer.append(format("[%d,%d,%d,%d]", localTime.getHour(), localTime.getMinute(), localTime.getSecond(),
                                localTime.getNano()));
                    } else if (colDisplayType == DECIMAL || colDisplayType == INTEGER || colDisplayType == CODELOOKUP) {
                        writer.append(currVal);
                    } else {
                        writer.append(doubleQuote + replace(String.valueOf(currVal), doubleQuote, slashDoubleQuote) + doubleQuote);
                    }
                } else {
                    writer.append("null");
                }
                if (j < (rSize - 1)) {
                    writer.append(",\n");
                }
            }

            if (i < (data.size() - 1)) {
                writer.append("},");
            } else {
                writer.append("}");
            }
        }

        writer.append("\n]");
        return writer.toString();
    }

    private boolean isExplicitlyUnique(String tableName, String columnName, List<IndexDetail> indexDefinitions) {
        String keyNameToCheck = datatableKeywordGenerator.generateUniqueKeyName(tableName, columnName);
        return checkKeyPresent(keyNameToCheck, indexDefinitions);
    }

    @Override
    public boolean isExplicitlyUnique(String tableName, String columnName) {
        return isExplicitlyUnique(tableName, columnName, getDatatableIndexData(tableName));
    }

    private boolean isExplicitlyIndexed(String tableName, String columnName, List<IndexDetail> indexDefinitions) {
        String keyNameToCheck = datatableKeywordGenerator.generateIndexName(tableName, columnName);
        return checkKeyPresent(keyNameToCheck, indexDefinitions);
    }

    @Override
    public boolean isExplicitlyIndexed(String tableName, String columnName) {
        return isExplicitlyIndexed(tableName, columnName, getDatatableIndexData(tableName));
    }

    private boolean checkKeyPresent(String keyNameToCheck, List<IndexDetail> indexDefinitions) {
        for (IndexDetail indexDetail : indexDefinitions) {
            if (indexDetail.getIndexName().equals(keyNameToCheck)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("AvoidHidingCauseException")
    private List<IndexDetail> getDatatableIndexData(String tableName) {
        try {
            return databaseIndependentQueryService.getTableIndexes(dataSource, tableName);
        } catch (IllegalArgumentException e) {
            throw new DatatableNotFoundException(tableName);
        }
    }

    /*
     * Candidate for using caching there to get allowed 'column values' from code/codevalue tables
     */
    private List<ResultsetColumnValueData> retrieveCodeValues(final String codeName) {
        final String sql = "select v.id, v.code_score, v.code_value from m_code m join m_code_value v on v.code_id = m.id where m.code_name = ? order by v.order_position, v.id";
        final SqlRowSet rsValues = this.jdbcTemplate.queryForRowSet(sql, codeName); // NOSONAR

        final List<ResultsetColumnValueData> columnValues = new ArrayList<>();

        rsValues.beforeFirst();
        while (rsValues.next()) {
            final Integer id = rsValues.getInt("id");
            final String codeValue = rsValues.getString("code_value");
            final Integer score = rsValues.getInt("code_score");

            columnValues.add(new ResultsetColumnValueData(id, codeValue, score));
        }

        return columnValues;
    }

    @SuppressWarnings("AvoidHidingCauseException")
    private SqlRowSet getTableMetaData(final String tableName) {
        try {
            return databaseIndependentQueryService.getTableColumns(dataSource, tableName);
        } catch (IllegalArgumentException e) {
            throw new DatatableNotFoundException(tableName);
        }
    }
}
