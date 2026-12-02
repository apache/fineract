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
package org.apache.fineract.portfolio.address.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.address.data.AddressData;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class AddressReadPlatformServiceImplTest {

    private static final int STATE_PROVINCE_COLUMN = 1;
    private static final int COUNTRY_COLUMN = 2;

    static Stream<Arguments> addressQueries() {
        final Consumer<AddressReadPlatformService> addressFields = service -> service.retrieveAddressFields(1L);
        final Consumer<AddressReadPlatformService> clientAddresses = service -> service.retrieveAllClientAddress(1L);
        return Stream.of(Arguments.of(Named.of("address fields", addressFields)),
                Arguments.of(Named.of("client addresses", clientAddresses)));
    }

    @ParameterizedTest
    @MethodSource("addressQueries")
    void stateProvinceAndCountryAreNullWhenTheColumnsAreNull(final Consumer<AddressReadPlatformService> query) throws SQLException {
        final ResultSet rs = resultSet();
        when(rs.wasNull()).thenReturn(true);

        final AddressData address = rowMapperOf(query).mapRow(rs, 0);

        assertThat(address.getStateProvinceId()).isNull();
        assertThat(address.getCountryId()).isNull();
    }

    @ParameterizedTest
    @MethodSource("addressQueries")
    void stateProvinceAndCountryAreReadWhenTheColumnsAreSet(final Consumer<AddressReadPlatformService> query) throws SQLException {
        final ResultSet rs = resultSet();
        when(rs.getLong("state_province_id")).thenReturn(5L);
        when(rs.getLong("country_id")).thenReturn(6L);
        when(rs.getLong(STATE_PROVINCE_COLUMN)).thenReturn(5L);
        when(rs.getLong(COUNTRY_COLUMN)).thenReturn(6L);

        final AddressData address = rowMapperOf(query).mapRow(rs, 0);

        assertThat(address.getStateProvinceId()).isEqualTo(5L);
        assertThat(address.getCountryId()).isEqualTo(6L);
    }

    private static ResultSet resultSet() throws SQLException {
        final ResultSet rs = mock(ResultSet.class);
        when(rs.findColumn("state_province_id")).thenReturn(STATE_PROVINCE_COLUMN);
        when(rs.findColumn("country_id")).thenReturn(COUNTRY_COLUMN);
        return rs;
    }

    @SuppressWarnings("unchecked")
    private static RowMapper<AddressData> rowMapperOf(final Consumer<AddressReadPlatformService> query) {
        final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        query.accept(new AddressReadPlatformServiceImpl(jdbcTemplate, mock(PlatformSecurityContext.class),
                mock(CodeValueReadPlatformService.class)));
        final ArgumentCaptor<RowMapper<AddressData>> rowMapper = ArgumentCaptor.forClass(RowMapper.class);
        verify(jdbcTemplate).query(anyString(), rowMapper.capture(), any(Object[].class));
        return rowMapper.getValue();
    }
}
