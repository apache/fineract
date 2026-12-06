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

import java.util.List;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetRowData;

public interface GenericDataService {

    GenericResultsetData fillGenericResultSet(String sql);

    GenericResultsetData fillGenericResultSet(String sql, Object... args);

    List<ResultsetColumnHeaderData> fillResultsetColumnHeaders(String tableName);

    /**
     * Same headers as {@link #fillResultsetColumnHeaders(String)}, possibly served from a short-lived per-node cache.
     * For read-only display (datatable listings, entity templates) only: never use it to validate input or build SQL.
     */
    List<ResultsetColumnHeaderData> fillResultsetColumnHeadersForDisplay(String tableName);

    /**
     * Drops the cached column headers of one table, for every tenant. Call after any DDL or registration change on it.
     */
    void evictColumnHeaders(String tableName);

    /** Drops every cached column header list, for example after a code value change. */
    void evictAll();

    List<ResultsetRowData> fillResultsetRowData(String sql, List<ResultsetColumnHeaderData> columnHeaders);

    List<ResultsetRowData> fillResultsetRowData(String sql, List<ResultsetColumnHeaderData> columnHeaders, Object... args);

    String generateJsonFromGenericResultsetData(GenericResultsetData grs);

    String replace(String str, String pattern, String replace);

    String wrapSQL(String sql);

    boolean isExplicitlyUnique(String tableName, String columnName);

    boolean isExplicitlyIndexed(String tableName, String columnName);
}
