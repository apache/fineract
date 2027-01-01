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
package org.apache.fineract.organisation.holiday.service;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.holiday.data.HolidayData;
import org.apache.fineract.organisation.holiday.domain.RescheduleType;
import org.apache.fineract.organisation.holiday.exception.HolidayNotFoundException;
import org.apache.fineract.query.QMHoliday;
import org.apache.fineract.query.QMHolidayOffice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class HolidayReadPlatformServiceImpl implements HolidayReadPlatformService {

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public Collection<HolidayData> retrieveAllHolidaysBySearchParamerters(final Long officeId, final LocalDate fromDate,
            final LocalDate toDate) {
        this.context.authenticatedUser();
        if (officeId == null) {
            return List.of();
        }

        final QMHoliday h = new QMHoliday("h");
        final QMHolidayOffice hf = new QMHolidayOffice("hf");

        final BooleanBuilder dates = new BooleanBuilder();
        if (fromDate != null) {
            dates.and(h.fromDate.goe(Date.valueOf(fromDate)));
        }
        if (toDate != null) {
            dates.and(h.toDate.loe(Date.valueOf(toDate)));
        }

        return queryFactory
                .select(h.id, h.name, h.description, h.fromDate, h.toDate, h.repaymentsRescheduledTo, h.reschedulingType, h.statusEnum)
                .from(h).innerJoin(hf).on(h.id.eq(hf.holidayId).and(hf.officeId.eq(officeId))).where(dates).fetch().stream()
                .map(row -> toHolidayData(row, h)).toList();
    }

    private static HolidayData toHolidayData(final Tuple row, final QMHoliday h) {
        return new HolidayData().setId(row.get(h.id)).setName(row.get(h.name)).setDescription(row.get(h.description))
                .setFromDate(toLocalDate(row.get(h.fromDate))).setToDate(toLocalDate(row.get(h.toDate)))
                .setRepaymentsRescheduledTo(toLocalDate(row.get(h.repaymentsRescheduledTo)))
                .setStatus(HolidayEnumerations.holidayStatusType(row.get(h.statusEnum))).setReschedulingType(row.get(h.reschedulingType));
    }

    private static LocalDate toLocalDate(final Date date) {
        return date == null ? null : date.toLocalDate();
    }

    @Override
    @Transactional(readOnly = true)
    public HolidayData retrieveHoliday(Long holidayId) {
        final QMHoliday h = new QMHoliday("h");

        final Tuple row = queryFactory
                .select(h.id, h.name, h.description, h.fromDate, h.toDate, h.repaymentsRescheduledTo, h.reschedulingType, h.statusEnum)
                .from(h).where(h.id.eq(holidayId)).fetchOne();
        if (row == null) {
            throw new HolidayNotFoundException(holidayId);
        }
        return toHolidayData(row, h);
    }

    @Override
    public List<EnumOptionData> retrieveRepaymentScheduleUpdationTyeOptions() {

        final List<EnumOptionData> repSchUpdationTypeOptions = Arrays.asList(
                HolidayEnumerations.rescheduleType(RescheduleType.RESCHEDULETOSPECIFICDATE),
                HolidayEnumerations.rescheduleType(RescheduleType.RESCHEDULETONEXTREPAYMENTDATE));
        return repSchUpdationTypeOptions;
    }

}
