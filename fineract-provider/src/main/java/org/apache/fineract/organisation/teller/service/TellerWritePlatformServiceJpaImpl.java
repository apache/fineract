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
package org.apache.fineract.organisation.teller.service;

import jakarta.persistence.PersistenceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
import org.apache.fineract.organisation.staff.exception.StaffNotFoundException;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.domain.CashierRepository;
import org.apache.fineract.organisation.teller.domain.CashierTransaction;
import org.apache.fineract.organisation.teller.domain.CashierTransactionRepository;
import org.apache.fineract.organisation.teller.domain.CashierTxnType;
import org.apache.fineract.organisation.teller.domain.Teller;
import org.apache.fineract.organisation.teller.domain.TellerRepositoryWrapper;
import org.apache.fineract.organisation.teller.domain.TellerStatus;
import org.apache.fineract.organisation.teller.exception.CashierExistForTellerException;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.serialization.TellerCommandFromApiJsonDeserializer;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.transaction.annotation.Transactional;

@AllArgsConstructor
@Slf4j
public class TellerWritePlatformServiceJpaImpl implements TellerWritePlatformService {

    /** The cashier fields that decide when the assignment applies, see {@link #updateCashierAllocation}. */
    private static final Set<String> CASHIER_SCHEDULE_PARAMETERS = Set.of(TellerCommandFromApiJsonDeserializer.START_DATE,
            TellerCommandFromApiJsonDeserializer.END_DATE, TellerCommandFromApiJsonDeserializer.IS_FULL_DAY,
            TellerCommandFromApiJsonDeserializer.HOUR_START_TIME, TellerCommandFromApiJsonDeserializer.MIN_START_TIME,
            TellerCommandFromApiJsonDeserializer.HOUR_END_TIME, TellerCommandFromApiJsonDeserializer.MIN_END_TIME);

    protected final PlatformSecurityContext context;
    protected final TellerCommandFromApiJsonDeserializer fromApiJsonDeserializer;
    protected final TellerRepositoryWrapper tellerRepositoryWrapper;
    protected final OfficeRepositoryWrapper officeRepositoryWrapper;
    protected final StaffRepository staffRepository;
    protected final CashierRepository cashierRepository;
    protected final CashierTransactionRepository cashierTxnRepository;
    protected final JournalEntryRepository glJournalEntryRepository;
    protected final FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    protected final CashierTransactionDataValidator cashierTransactionDataValidator;

    @Override
    @Transactional
    public CommandProcessingResult createTeller(JsonCommand command) {
        try {
            this.context.authenticatedUser();

            final Long officeId = command.longValueOfParameterNamed("officeId");

            this.fromApiJsonDeserializer.validateForCreateAndUpdateTeller(command.json());

            // final Office parent =
            // validateUserPriviledgeOnOfficeAndRetrieve(currentUser, officeId);
            final Office tellerOffice = this.officeRepositoryWrapper.findOneWithNotFoundDetection(officeId);
            final String name = command.stringValueOfParameterNamed("name");
            final String description = command.stringValueOfParameterNamed("description");
            final LocalDate startDate = command.localDateValueOfParameterNamed("startDate");
            final LocalDate endDate = command.localDateValueOfParameterNamed("endDate");
            final Integer tellerStatusInt = command.integerValueOfParameterNamed("status");
            final TellerStatus status = TellerStatus.fromInt(tellerStatusInt);

            final Teller teller = new Teller().setOffice(tellerOffice).setName(name).setDescription(description).setStartDate(startDate)
                    .setEndDate(endDate).setStatus(status.getValue());

            // pre save to generate id for use in office hierarchy
            this.tellerRepositoryWrapper.saveAndFlush(teller);

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(teller.getId()) //
                    .withOfficeId(teller.getOffice().getId()) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleTellerDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleTellerDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    @Override
    @Transactional
    public CommandProcessingResult modifyTeller(Long tellerId, JsonCommand command) {
        try {

            final Long officeId = command.longValueOfParameterNamed("officeId");
            final Office tellerOffice = this.officeRepositoryWrapper.findOneWithNotFoundDetection(officeId);
            final AppUser currentUser = this.context.authenticatedUser();

            this.fromApiJsonDeserializer.validateForCreateAndUpdateTeller(command.json());

            final Teller teller = validateUserPriviledgeOnTellerAndRetrieve(currentUser, tellerId);

            final Map<String, Object> changes = updateTeller(teller, tellerOffice, command);

            if (!changes.isEmpty()) {
                this.tellerRepositoryWrapper.saveAndFlush(teller);
            }

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(teller.getId()) //
                    .withOfficeId(teller.officeId()) //
                    .with(changes) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleTellerDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleTellerDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    /*
     * used to restrict modifying operations to office that are either the users office or lower (child) in the office
     * hierarchy
     */
    private Teller validateUserPriviledgeOnTellerAndRetrieve(final AppUser currentUser, final Long tellerId) {

        final Long userOfficeId = currentUser.getOffice().getId();
        final Office userOffice = this.officeRepositoryWrapper.findOfficeHierarchy(userOfficeId);
        final Teller tellerToReturn = this.tellerRepositoryWrapper.findOneWithNotFoundDetection(tellerId);
        final Long tellerOfficeId = tellerToReturn.officeId();
        if (userOffice.doesNotHaveAnOfficeInHierarchyWithId(tellerOfficeId)) {
            throw new NoAuthorizationException("User does not have sufficient priviledges to act on the provided office.");
        }
        return tellerToReturn;
    }

    @Override
    @Transactional
    public CommandProcessingResult deleteTeller(Long tellerId) {

        Teller teller = tellerRepositoryWrapper.findOneWithNotFoundDetection(tellerId);
        Set<Cashier> isTellerIdPresentInCashier = teller.getCashiers();

        for (final Cashier tellerIdInCashier : isTellerIdPresentInCashier) {
            if (tellerIdInCashier.getTeller().getId().toString().equalsIgnoreCase(tellerId.toString())) {
                throw new CashierExistForTellerException(tellerId);
            }

        }
        tellerRepositoryWrapper.delete(teller);
        return new CommandProcessingResultBuilder() //
                .withEntityId(teller.getId()) //
                .build();

    }

    /*
     * Guaranteed to throw an exception no matter what the data integrity issue is.
     */
    private void handleTellerDataIntegrityIssues(final JsonCommand command, final Throwable realCause, final Exception dve) {
        if (realCause.getMessage().contains("m_tellers_office_name_unq")) {
            final String name = command.stringValueOfParameterNamed("name");
            throw new PlatformDataIntegrityException("error.msg.teller.duplicate.name", "Teller with name `" + name + "` already exists",
                    "name", name);
        }

        log.error("Error occurred.", dve);
        throw ErrorHandler.getMappable(dve, "error.msg.teller.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource: " + realCause.getMessage());
    }

    @Override
    public CommandProcessingResult allocateCashierToTeller(final Long tellerId, JsonCommand command) {
        try {
            this.context.authenticatedUser();
            Long hourStartTime;
            Long minStartTime;
            Long hourEndTime;
            Long minEndTime;
            String startTime = " ";
            String endTime = " ";
            final Teller teller = this.tellerRepositoryWrapper.findOneWithNotFoundDetection(tellerId);
            final Office tellerOffice = teller.getOffice();

            final Long staffId = command.longValueOfParameterNamed("staffId");

            this.fromApiJsonDeserializer.validateForAllocateCashier(command.json());

            final Staff staff = this.staffRepository.findById(staffId).orElseThrow(() -> new StaffNotFoundException(staffId));
            final Boolean isFullDay = command.booleanObjectValueOfParameterNamed("isFullDay");
            if (!isFullDay) {
                hourStartTime = command.longValueOfParameterNamed("hourStartTime");
                minStartTime = command.longValueOfParameterNamed("minStartTime");

                if (minStartTime == 0) {
                    startTime = hourStartTime.toString() + ":" + minStartTime.toString() + "0";
                } else {
                    startTime = hourStartTime.toString() + ":" + minStartTime.toString();
                }

                hourEndTime = command.longValueOfParameterNamed("hourEndTime");
                minEndTime = command.longValueOfParameterNamed("minEndTime");
                if (minEndTime == 0) {
                    endTime = hourEndTime.toString() + ":" + minEndTime.toString() + "0";
                } else {
                    endTime = hourEndTime.toString() + ":" + minEndTime.toString();
                }

            }
            final String description = command.stringValueOfParameterNamed("description");
            final LocalDate startDate = command.localDateValueOfParameterNamed("startDate");
            final LocalDate endDate = command.localDateValueOfParameterNamed("endDate");
            final Cashier cashier = new Cashier().setOffice(tellerOffice).setTeller(teller).setStaff(staff).setDescription(description)
                    .setStartDate(startDate).setEndDate(endDate).setIsFullDay(isFullDay).setStartTime(startTime).setEndTime(endTime);
            this.cashierTransactionDataValidator.validateCashierAllowedDateAndTime(cashier, teller);

            this.cashierRepository.save(cashier);

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(teller.getId()) //
                    .withSubEntityId(cashier.getId()) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleTellerDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleTellerDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    @Override
    @Transactional
    public CommandProcessingResult updateCashierAllocation(Long tellerId, Long cashierId, JsonCommand command) {
        try {
            final AppUser currentUser = this.context.authenticatedUser();

            this.fromApiJsonDeserializer.validateForAllocateCashier(command.json());

            final Long staffId = command.longValueOfParameterNamed("staffId");
            final Staff staff = this.staffRepository.findById(staffId).orElseThrow(() -> new StaffNotFoundException(staffId));

            final Cashier cashier = validateUserPriviledgeOnCashierAndRetrieve(currentUser, tellerId, cashierId);

            final boolean staffChanged = !staff.getId().equals(cashier.getStaff().getId());
            cashier.setStaff(staff);

            // TODO - check if staff office and teller office match

            final Map<String, Object> changes = updateCashier(cashier, command);
            // Only a new staff member, dates or hours can create an overlap, so other changes (e.g. the description)
            // still
            // work on an existing assignment that predates the overlap check
            if (staffChanged || !Collections.disjoint(changes.keySet(), CASHIER_SCHEDULE_PARAMETERS)) {
                this.cashierTransactionDataValidator.validateCashierAllowedDateAndTime(cashier, cashier.getTeller());
            }

            if (!changes.isEmpty()) {
                this.cashierRepository.saveAndFlush(cashier);
            }

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(cashier.getTeller().getId()) //
                    .withSubEntityId(cashier.getId()) //
                    .with(changes) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleTellerDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleTellerDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    private Cashier validateUserPriviledgeOnCashierAndRetrieve(final AppUser currentUser, final Long tellerId, final Long cashierId) {

        validateUserPriviledgeOnTellerAndRetrieve(currentUser, tellerId);

        return findCashierOfTeller(tellerId, cashierId);
    }

    private Cashier findCashierOfTeller(final Long tellerId, final Long cashierId) {
        final Cashier cashier = this.cashierRepository.findById(cashierId).orElseThrow(() -> new CashierNotFoundException(cashierId));
        // a persisted cashier always references a persisted teller, so its id is compared whenever it is present
        final Long ownerId = cashier.getTeller() == null ? null : cashier.getTeller().getId();
        if (ownerId != null && !ownerId.equals(tellerId)) {
            throw new CashierNotFoundException(cashierId);
        }
        return cashier;
    }

    /**
     * Loads the cashier of the teller and checks that the teller's office is within the current user's office
     * hierarchy.
     */
    private Cashier findCashierOfTellerInUserScope(final Long tellerId, final Long cashierId) {
        final Cashier cashier = findCashierOfTeller(tellerId, cashierId);
        final Teller owner = cashier.getTeller();
        if (owner != null) {
            this.context.validateAccessRights(owner.getOffice().getHierarchy());
        }
        return cashier;
    }

    @Override
    @Transactional
    public CommandProcessingResult deleteCashierAllocation(Long tellerId, Long cashierId, JsonCommand command) {
        try {
            final AppUser currentUser = this.context.authenticatedUser();
            final Cashier cashier = validateUserPriviledgeOnCashierAndRetrieve(currentUser, tellerId, cashierId);
            this.cashierRepository.delete(cashier);

        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleTellerDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleTellerDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }

        return new CommandProcessingResultBuilder() //
                .withEntityId(cashierId) //
                .build();
    }

    /*
     * @Override public CommandProcessingResult inwardCashToCashier (final Long cashierId, final CashierTransaction
     * cashierTxn) { CashierTxnType txnType = CashierTxnType.INWARD_CASH_TXN; // pre save to generate id for use in
     * office hierarchy this.cashierTxnRepository.save(cashierTxn); }
     */

    @Override
    public CommandProcessingResult allocateCashToCashier(final Long cashierId, JsonCommand command) {
        return doTransactionForCashier(command.entityId(), cashierId, CashierTxnType.ALLOCATE, command);
    }

    @Override
    public CommandProcessingResult settleCashFromCashier(final Long cashierId, JsonCommand command) {
        findCashierOfTellerInUserScope(command.entityId(), cashierId);
        this.cashierTransactionDataValidator.validateSettleCashAndCashOutTransactions(cashierId, command);

        return doTransactionForCashier(command.entityId(), cashierId, CashierTxnType.SETTLE, command);
    }

    private CommandProcessingResult doTransactionForCashier(final Long tellerId, final Long cashierId, final CashierTxnType txnType,
            JsonCommand command) {
        try {
            final AppUser currentUser = this.context.authenticatedUser();

            final Cashier cashier = findCashierOfTellerInUserScope(tellerId, cashierId);

            this.fromApiJsonDeserializer.validateForCashTxnForCashier(command.json());

            final BigDecimal txnAmount = command.bigDecimalValueOfParameterNamed("txnAmount");
            final LocalDate txnDate = command.localDateValueOfParameterNamed("txnDate");
            final String entityType = command.stringValueOfParameterNamed("entityType");
            final String txnNote = command.stringValueOfParameterNamed("txnNote");
            final Long entityId = command.longValueOfParameterNamed("entityId");
            final String currencyCode = command.stringValueOfParameterNamed("currencyCode");

            // TODO: get client/loan/savings details
            final CashierTransaction cashierTxn = new CashierTransaction().setCashier(cashier).setTxnType(txnType.getId())
                    .setTxnAmount(txnAmount).setTxnDate(txnDate).setEntityType(entityType).setEntityId(entityId).setTxnNote(txnNote)
                    .setCurrencyCode(currencyCode);

            this.cashierTxnRepository.save(cashierTxn);

            // Pass the journal entries
            FinancialActivityAccount mainVaultFinancialActivityAccount = this.financialActivityAccountRepositoryWrapper
                    .findByFinancialActivityTypeWithNotFoundDetection(FinancialActivity.CASH_AT_MAINVAULT.getValue());
            FinancialActivityAccount tellerCashFinancialActivityAccount = this.financialActivityAccountRepositoryWrapper
                    .findByFinancialActivityTypeWithNotFoundDetection(FinancialActivity.CASH_AT_TELLER.getValue());
            GLAccount creditAccount = null;
            GLAccount debitAccount = null;
            if (txnType.equals(CashierTxnType.ALLOCATE)) {
                debitAccount = tellerCashFinancialActivityAccount.getGlAccount();
                creditAccount = mainVaultFinancialActivityAccount.getGlAccount();
            } else if (txnType.equals(CashierTxnType.SETTLE)) {
                debitAccount = mainVaultFinancialActivityAccount.getGlAccount();
                creditAccount = tellerCashFinancialActivityAccount.getGlAccount();
            }

            final Office cashierOffice = cashier.getTeller().getOffice();

            final Long time = System.currentTimeMillis();
            final String uniqueVal = String.valueOf(time) + currentUser.getId() + cashierOffice.getId();
            final String transactionId = Long.toHexString(Long.parseLong(uniqueVal));

            final JournalEntry debitJournalEntry = JournalEntry.createNew(cashierOffice, null, // payment
                                                                                               // detail
                    debitAccount, cashierTxn.getCurrencyCode(),

                    transactionId, false, // manual entry
                    cashierTxn.getTxnDate(), JournalEntryType.DEBIT, cashierTxn.getTxnAmount(), cashierTxn.getTxnNote(), // Description
                    null, null, null, // entity Type, entityId, reference number
                    null, null, null, null); // Loan
                                             // and
                                             // Savings
                                             // Txn

            final JournalEntry creditJournalEntry = JournalEntry.createNew(cashierOffice, null, // payment
                                                                                                // detail
                    creditAccount, cashierTxn.getCurrencyCode(),

                    transactionId, false, // manual entry
                    cashierTxn.getTxnDate(), JournalEntryType.CREDIT, cashierTxn.getTxnAmount(), cashierTxn.getTxnNote(), // Description
                    null, null, null, // entity Type, entityId, reference number
                    null, null, null, null); // Loan
                                             // and
                                             // Savings
                                             // Txn

            this.glJournalEntryRepository.saveAndFlush(debitJournalEntry);
            this.glJournalEntryRepository.saveAndFlush(creditJournalEntry);

            return new CommandProcessingResultBuilder() //
                    .withCommandId(command.commandId()) //
                    .withEntityId(cashier.getId()) //
                    .withSubEntityId(cashierTxn.getId()) //
                    .build();
        } catch (final JpaSystemException | DataIntegrityViolationException dve) {
            handleTellerDataIntegrityIssues(command, dve.getMostSpecificCause(), dve);
            return CommandProcessingResult.empty();
        } catch (final PersistenceException dve) {
            Throwable throwable = ExceptionUtils.getRootCause(dve.getCause());
            handleTellerDataIntegrityIssues(command, throwable, dve);
            return CommandProcessingResult.empty();
        }
    }

    private Map<String, Object> updateTeller(final Teller teller, final Office tellerOffice, final JsonCommand command) {
        final Map<String, Object> actualChanges = new LinkedHashMap<>(7);

        final String dateFormatAsInput = command.dateFormat();
        final String localeAsInput = command.locale();

        final String officeIdParamName = "officeId";
        if (command.isChangeInLongParameterNamed(officeIdParamName, teller.officeId())) {
            final long newValue = command.longValueOfParameterNamed(officeIdParamName);
            actualChanges.put(officeIdParamName, newValue);
            teller.setOffice(tellerOffice);
        }

        final String nameParamName = "name";
        if (command.isChangeInStringParameterNamed(nameParamName, teller.getName())) {
            final String newValue = command.stringValueOfParameterNamed(nameParamName);
            actualChanges.put(nameParamName, newValue);
            teller.setName(newValue);
        }

        final String descriptionParamName = "description";
        if (command.isChangeInStringParameterNamed(descriptionParamName, teller.getDescription())) {
            final String newValue = command.stringValueOfParameterNamed(descriptionParamName);
            actualChanges.put(descriptionParamName, newValue);
            teller.setDescription(newValue);
        }

        final String startDateParamName = "startDate";
        if (command.isChangeInLocalDateParameterNamed(startDateParamName, teller.getStartDate())) {
            final String valueAsInput = command.stringValueOfParameterNamed(startDateParamName);
            actualChanges.put(startDateParamName, valueAsInput);
            actualChanges.put("dateFormat", dateFormatAsInput);
            actualChanges.put("locale", localeAsInput);

            teller.setStartDate(command.localDateValueOfParameterNamed(startDateParamName));
        }

        final String endDateParamName = "endDate";
        if (command.isChangeInLocalDateParameterNamed(endDateParamName, teller.getEndDate())) {
            final String valueAsInput = command.stringValueOfParameterNamed(endDateParamName);
            actualChanges.put(endDateParamName, valueAsInput);
            actualChanges.put("dateFormat", dateFormatAsInput);
            actualChanges.put("locale", localeAsInput);

            teller.setEndDate(command.localDateValueOfParameterNamed(endDateParamName));
        }

        final String statusParamName = "status";
        if (command.isChangeInIntegerParameterNamed(statusParamName, teller.getStatus())) {
            final Integer valueAsInput = command.integerValueOfParameterNamed(statusParamName);
            actualChanges.put(statusParamName, valueAsInput);
            final Integer newValue = command.integerValueOfParameterNamed(statusParamName);
            final TellerStatus status = TellerStatus.fromInt(newValue);
            if (status != TellerStatus.INVALID) {
                teller.setStatus(status.getValue());
            }
        }

        return actualChanges;
    }

    private Map<String, Object> updateCashier(final Cashier cashier, final JsonCommand command) {
        final Map<String, Object> actualChanges = new LinkedHashMap<>(7);

        final String dateFormatAsInput = command.dateFormat();
        final String localeAsInput = command.locale();

        final String descriptionParamName = "description";
        if (command.isChangeInStringParameterNamed(descriptionParamName, cashier.getDescription())) {
            final String newValue = command.stringValueOfParameterNamed(descriptionParamName);
            actualChanges.put(descriptionParamName, newValue);
            cashier.setDescription(newValue);
        }

        final String startDateParamName = "startDate";
        if (command.isChangeInLocalDateParameterNamed(startDateParamName, cashier.getStartDate())) {
            final String valueAsInput = command.stringValueOfParameterNamed(startDateParamName);
            actualChanges.put(startDateParamName, valueAsInput);
            actualChanges.put("dateFormat", dateFormatAsInput);
            actualChanges.put("locale", localeAsInput);

            cashier.setStartDate(command.localDateValueOfParameterNamed(startDateParamName));
        }

        final String endDateParamName = "endDate";
        if (command.isChangeInLocalDateParameterNamed(endDateParamName, cashier.getEndDate())) {
            final String valueAsInput = command.stringValueOfParameterNamed(endDateParamName);
            actualChanges.put(endDateParamName, valueAsInput);
            actualChanges.put("dateFormat", dateFormatAsInput);
            actualChanges.put("locale", localeAsInput);

            cashier.setEndDate(command.localDateValueOfParameterNamed(endDateParamName));
        }

        final String isFullDayParamName = TellerCommandFromApiJsonDeserializer.IS_FULL_DAY;
        final Boolean fullDayFlag = command.booleanObjectValueOfParameterNamed(isFullDayParamName);
        if (command.isChangeInBooleanParameterNamed(isFullDayParamName, cashier.getIsFullDay())) {
            final Boolean newValue = command.booleanObjectValueOfParameterNamed(isFullDayParamName);
            actualChanges.put(isFullDayParamName, newValue);
            cashier.setIsFullDay(newValue);
        }

        if (!fullDayFlag) {
            final String hourStartTimeParamName = TellerCommandFromApiJsonDeserializer.HOUR_START_TIME;
            final String minStartTimeParamName = TellerCommandFromApiJsonDeserializer.MIN_START_TIME;
            final String hourEndTimeParamName = TellerCommandFromApiJsonDeserializer.HOUR_END_TIME;
            final String minEndTimeParamName = TellerCommandFromApiJsonDeserializer.MIN_END_TIME;

            if (command.isChangeInLongParameterNamed(hourStartTimeParamName, cashier.getHourFromStartTime())
                    || command.isChangeInLongParameterNamed(minStartTimeParamName, cashier.getMinFromStartTime())) {
                final String newStartHour = formatTimeUnit(command.stringValueOfParameterNamed(hourStartTimeParamName));
                actualChanges.put(hourStartTimeParamName, newStartHour);
                final String newStartMin = formatTimeUnit(command.stringValueOfParameterNamed(minStartTimeParamName));
                actualChanges.put(minStartTimeParamName, newStartMin);
                cashier.setStartTime(newStartHour + ":" + newStartMin);
            }

            if (command.isChangeInLongParameterNamed(hourEndTimeParamName, cashier.getHourFromEndTime())
                    || command.isChangeInLongParameterNamed(minEndTimeParamName, cashier.getMinFromEndTime())) {
                final String newEndHour = formatTimeUnit(command.stringValueOfParameterNamed(hourEndTimeParamName));
                actualChanges.put(hourEndTimeParamName, newEndHour);
                final String newEndMin = formatTimeUnit(command.stringValueOfParameterNamed(minEndTimeParamName));
                actualChanges.put(minEndTimeParamName, newEndMin);
                cashier.setEndTime(newEndHour + ":" + newEndMin);
            }
        }

        return actualChanges;
    }

    private String formatTimeUnit(final String value) {
        return "0".equalsIgnoreCase(value) ? value + "0" : value;
    }

}
