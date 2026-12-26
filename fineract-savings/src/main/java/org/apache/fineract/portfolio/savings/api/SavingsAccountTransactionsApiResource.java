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
package org.apache.fineract.portfolio.savings.api;

import com.google.gson.JsonObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriInfo;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.CommandWrapperBuilder;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.annotation.AlternativeOperationId;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.apache.fineract.infrastructure.core.api.ApiParameterHelper;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.jersey.serializer.legacy.JsonLocalDateArrayFormat;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.JsonParserHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.PagedLocalRequest;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReadService;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.SavingsApiConstants;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionData;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountNotFoundException;
import org.apache.fineract.portfolio.savings.exception.SavingsAccountTransactionNotFoundException;
import org.apache.fineract.portfolio.savings.service.SavingsAccountReadPlatformService;
import org.apache.fineract.portfolio.savings.service.search.SavingsAccountTransactionSearchService;
import org.apache.fineract.portfolio.search.data.AdvancedQueryRequest;
import org.apache.fineract.portfolio.search.data.TransactionSearchRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Path("/v1/savingsaccounts")
@Component
// the parameters the Gson serialization supported for ?fields=
@PartialResponseParameters({ SavingsApiConstants.idParamName, "accountId", SavingsApiConstants.accountNoParamName,
        SavingsApiConstants.externalIdParamName, "currency", "amount", SavingsApiConstants.dateParamName,
        SavingsApiConstants.transactionTimeParamName, SavingsApiConstants.paymentDetailDataParamName,
        SavingsApiConstants.runningBalanceParamName, SavingsApiConstants.reversedParamName, SavingsApiConstants.noteParamName })
@Tag(name = "Savings Account Transactions", description = "")
@RequiredArgsConstructor
public class SavingsAccountTransactionsApiResource {

    private final PlatformSecurityContext context;
    private final DefaultToApiJsonSerializer<SavingsAccountTransactionData> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;
    private final SavingsAccountReadPlatformService savingsAccountReadPlatformService;
    private final PaymentTypeReadService paymentTypeReadPlatformService;
    private final SavingsAccountTransactionSearchService transactionsSearchService;

    @GET
    @JsonLocalDateArrayFormat
    @Path("{savingsId}/transactions/template")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a savings account transaction template", operationId = "retrieveTemplateSavingsAccountTransaction")
    @AlternativeOperationId("retrieveTemplate_19")
    @ApiResponse(responseCode = "default", description = "default response", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "string")))
    public SavingsAccountTransactionData retrieveTemplate(@PathParam("savingsId") final Long savingsId) {
        return retrieveTemplate(savingsId, null);
    }

    @GET
    @JsonLocalDateArrayFormat
    @Path("external-id/{savingsExternalId}/transactions/template")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a savings account transaction template", operationId = "retrieveTemplateSavingsAccountTransactionBySavingsExternalId")
    @ApiResponse(responseCode = "default", description = "default response", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "string")))
    public SavingsAccountTransactionData retrieveTemplate(@PathParam("savingsExternalId") final String savingsExternalId) {
        return retrieveTemplate(null, savingsExternalId);
    }

    private SavingsAccountTransactionData retrieveTemplate(final Long savingsId, final String savingsExternalIdStr) {
        this.context.authenticatedUser().validateHasReadPermission(SavingsApiConstants.SAVINGS_ACCOUNT_RESOURCE_NAME);
        final Long resolvedSavingsId = getResolvedSavingsId(savingsId, ExternalIdFactory.produce(savingsExternalIdStr));

        // FIXME - KW - for now just send back generic default information for
        // both deposit/withdrawal templates
        final SavingsAccountTransactionData savingsAccount = this.savingsAccountReadPlatformService
                .retrieveDepositTransactionTemplate(resolvedSavingsId, DepositAccountType.SAVINGS_DEPOSIT);
        final Collection<PaymentTypeData> paymentTypeOptions = this.paymentTypeReadPlatformService.retrieveAllPaymentTypes();
        return SavingsAccountTransactionData.templateOnTop(savingsAccount, paymentTypeOptions);
    }

    @GET
    @JsonLocalDateArrayFormat
    @Path("{savingsId}/transactions/{transactionId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a savings account transaction", operationId = "retrieveOneSavingsAccountTransaction")
    @AlternativeOperationId("retrieveOne_24")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionData.class)))
    public SavingsAccountTransactionData retrieveOne(@PathParam("savingsId") final Long savingsId,
            @PathParam("transactionId") final Long transactionId, @Context final UriInfo uriInfo) {
        return retrieveOne(savingsId, null, transactionId, null, uriInfo);
    }

    @GET
    @JsonLocalDateArrayFormat
    @Path("external-id/{savingsExternalId}/transactions/{transactionId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a savings account transaction", operationId = "retrieveOneSavingsAccountTransactionBySavingsExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionData.class)))
    public SavingsAccountTransactionData retrieveOne(@PathParam("savingsExternalId") final String savingsExternalId,
            @PathParam("transactionId") final Long transactionId, @Context final UriInfo uriInfo) {
        return retrieveOne(null, savingsExternalId, transactionId, null, uriInfo);
    }

    private SavingsAccountTransactionData retrieveOne(final Long savingsId, final String savingsExternalIdStr, final Long transactionId,
            final String transactionExternalIdStr, final UriInfo uriInfo) {
        this.context.authenticatedUser().validateHasReadPermission(SavingsApiConstants.SAVINGS_ACCOUNT_RESOURCE_NAME);
        final Long resolvedSavingsId = getResolvedSavingsId(savingsId, ExternalIdFactory.produce(savingsExternalIdStr));
        final Long resolvedTransactionId = getResolvedSavingsTransactionId(resolvedSavingsId, transactionId,
                ExternalIdFactory.produce(transactionExternalIdStr));

        SavingsAccountTransactionData transactionData = this.savingsAccountReadPlatformService.retrieveSavingsTransaction(resolvedSavingsId,
                resolvedTransactionId, DepositAccountType.SAVINGS_DEPOSIT);
        if (ApiParameterHelper.template(uriInfo.getQueryParameters())) {
            final Collection<PaymentTypeData> paymentTypeOptions = this.paymentTypeReadPlatformService.retrieveAllPaymentTypes();
            transactionData = SavingsAccountTransactionData.templateOnTop(transactionData, paymentTypeOptions);
        }

        return transactionData;
    }

    @GET
    @JsonLocalDateArrayFormat
    @Path("{savingsId}/transactions/external-id/{transactionExternalId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a savings account transaction by external ID", operationId = "retrieveOneSavingsAccountTransactionByExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionData.class)))
    public SavingsAccountTransactionData retrieveOne(@PathParam("savingsId") final Long savingsId,
            @PathParam("transactionExternalId") final String transactionExternalId, @Context final UriInfo uriInfo) {
        return retrieveOne(savingsId, null, null, transactionExternalId, uriInfo);
    }

    @GET
    @JsonLocalDateArrayFormat
    @Path("external-id/{savingsExternalId}/transactions/external-id/{transactionExternalId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a savings account transaction by external ID", operationId = "retrieveOneSavingsAccountTransactionBySavingsAndTransactionExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionData.class)))
    public SavingsAccountTransactionData retrieveOne(@PathParam("savingsExternalId") final String savingsExternalId,
            @PathParam("transactionExternalId") final String transactionExternalId, @Context final UriInfo uriInfo) {
        return retrieveOne(null, savingsExternalId, null, transactionExternalId, uriInfo);
    }

    @GET
    @Path("{savingsId}/transactions/search")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Search Savings Account Transactions", operationId = "searchSavingsAccountTransactions")
    @AlternativeOperationId("searchTransactions")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.SavingsAccountTransactionsSearchResponse.class)))
    public String searchTransactions(@PathParam("savingsId") @Parameter(description = "savings account id") final Long savingsId,
            @QueryParam("fromDate") @Parameter(description = "minimum value date (inclusive)", example = "2023-08-08") final String fromDate,
            @QueryParam("toDate") @Parameter(description = "maximum value date (inclusive)", example = "2023-08-15") final String toDate,
            @QueryParam("fromSubmittedDate") @Parameter(description = "minimum booking date (inclusive)", example = "2023-08-08") final String fromSubmittedDate,
            @QueryParam("toSubmittedDate") @Parameter(description = "maximum booking date (inclusive)", example = "2023-08-15") final String toSubmittedDate,
            @QueryParam("fromAmount") @Parameter(description = "minimum transaction amount (inclusive)", example = "1000") final BigDecimal fromAmount,
            @QueryParam("toAmount") @Parameter(description = "maximum transaction amount (inclusive)", example = "50000000") final BigDecimal toAmount,
            @QueryParam("types") @Parameter(description = "transaction types", example = "1,2,4,20,21") final String types,
            @QueryParam("credit") @Parameter(description = "credit") final Boolean credit,
            @QueryParam("debit") @Parameter(description = "debit") final Boolean debit,
            @QueryParam("offset") @Parameter(description = "offset") final Integer offset,
            @QueryParam("limit") @Parameter(description = "limit") final Integer limit,
            @QueryParam("orderBy") @Parameter(description = "sort properties", example = "createdDate,transactionDate,id") final String orderBy,
            @QueryParam("sortOrder") @Parameter(description = "sort direction") final Sort.Direction sortOrder,
            @QueryParam("locale") @Parameter(description = "locale") final String localeString,
            @QueryParam("dateFormat") @Parameter(description = "date format", example = "yyyy-MM-dd") String dateFormat) {

        return searchTransactions(savingsId, null, fromDate, toDate, fromSubmittedDate, toSubmittedDate, fromAmount, toAmount, types,
                credit, debit, offset, limit, orderBy, sortOrder, localeString, dateFormat);
    }

    @GET
    @Path("external-id/{savingsExternalId}/transactions/search")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Search Savings Account Transactions", operationId = "searchSavingsAccountTransactionsBySavingsExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.SavingsAccountTransactionsSearchResponse.class)))
    public String searchTransactions(
            @PathParam("savingsExternalId") @Parameter(description = "savings account external ID") final String savingsExternalId,
            @QueryParam("fromDate") @Parameter(description = "minimum value date (inclusive)", example = "2023-08-08") final String fromDate,
            @QueryParam("toDate") @Parameter(description = "maximum value date (inclusive)", example = "2023-08-15") final String toDate,
            @QueryParam("fromSubmittedDate") @Parameter(description = "minimum booking date (inclusive)", example = "2023-08-08") final String fromSubmittedDate,
            @QueryParam("toSubmittedDate") @Parameter(description = "maximum booking date (inclusive)", example = "2023-08-15") final String toSubmittedDate,
            @QueryParam("fromAmount") @Parameter(description = "minimum transaction amount (inclusive)", example = "1000") final BigDecimal fromAmount,
            @QueryParam("toAmount") @Parameter(description = "maximum transaction amount (inclusive)", example = "50000000") final BigDecimal toAmount,
            @QueryParam("types") @Parameter(description = "transaction types", example = "1,2,4,20,21") final String types,
            @QueryParam("credit") @Parameter(description = "credit") final Boolean credit,
            @QueryParam("debit") @Parameter(description = "debit") final Boolean debit,
            @QueryParam("offset") @Parameter(description = "offset") final Integer offset,
            @QueryParam("limit") @Parameter(description = "limit") final Integer limit,
            @QueryParam("orderBy") @Parameter(description = "sort properties", example = "createdDate,transactionDate,id") final String orderBy,
            @QueryParam("sortOrder") @Parameter(description = "sort direction") final Sort.Direction sortOrder,
            @QueryParam("locale") @Parameter(description = "locale") final String localeString,
            @QueryParam("dateFormat") @Parameter(description = "date format", example = "yyyy-MM-dd") final String dateFormat) {
        return searchTransactions(null, savingsExternalId, fromDate, toDate, fromSubmittedDate, toSubmittedDate, fromAmount, toAmount,
                types, credit, debit, offset, limit, orderBy, sortOrder, localeString, dateFormat);
    }

    private String searchTransactions(final Long savingsId, final String savingsExternalIdStr, final String fromDate, final String toDate,
            final String fromSubmittedDate, final String toSubmittedDate, final BigDecimal fromAmount, final BigDecimal toAmount,
            final String types, final Boolean credit, final Boolean debit, final Integer offset, final Integer limit, final String orderBy,
            final Sort.Direction sortOrder, final String localeString, final String dateFormat) {
        final Long resolvedSavingsId = getResolvedSavingsId(savingsId, ExternalIdFactory.produce(savingsExternalIdStr));
        final Locale locale = localeString == null ? null : JsonParserHelper.localeFromString(localeString);
        TransactionSearchRequest searchParameters = new TransactionSearchRequest().accountId(resolvedSavingsId)
                .fromDate(fromDate, dateFormat, locale).toDate(toDate, dateFormat, locale)
                .fromSubmittedDate(fromSubmittedDate, dateFormat, locale).toSubmittedDate(toSubmittedDate, dateFormat, locale)
                .fromAmount(fromAmount).toAmount(toAmount).types(types).credit(credit).debit(debit)
                .pageable(offset, limit, orderBy, sortOrder);
        Page<SavingsAccountTransactionData> transactionsData = transactionsSearchService.searchTransactions(resolvedSavingsId,
                searchParameters);
        return toApiJsonSerializer.serialize(transactionsData);
    }

    @POST
    @Path("{savingsId}/transactions/query")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Advanced search Savings Account Transactions", operationId = "advancedQuerySavingsAccountTransactions")
    @AlternativeOperationId("advancedQuery_1")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = List.class)))
    public String advancedQuery(@PathParam("savingsId") @Parameter(description = "savingsId") final Long savingsId,
            PagedLocalRequest<AdvancedQueryRequest> queryRequest, @Context final UriInfo uriInfo) {
        return advancedQuery(savingsId, null, queryRequest, uriInfo);
    }

    @POST
    @Path("external-id/{savingsExternalId}/transactions/query")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Advanced search Savings Account Transactions", operationId = "advancedQuerySavingsAccountTransactionsBySavingsExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = List.class)))
    public String advancedQuery(
            @PathParam("savingsExternalId") @Parameter(description = "savings account external ID") final String savingsExternalId,
            PagedLocalRequest<AdvancedQueryRequest> queryRequest, @Context final UriInfo uriInfo) {
        return advancedQuery(null, savingsExternalId, queryRequest, uriInfo);
    }

    private String advancedQuery(final Long savingsId, final String savingsExternalIdStr,
            final PagedLocalRequest<AdvancedQueryRequest> queryRequest, final UriInfo uriInfo) {
        final Long resolvedSavingsId = getResolvedSavingsId(savingsId, ExternalIdFactory.produce(savingsExternalIdStr));
        final Page<JsonObject> result = transactionsSearchService.queryAdvanced(resolvedSavingsId, queryRequest);
        return this.toApiJsonSerializer.serialize(result);
    }

    @POST
    @Path("{savingsId}/transactions")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Create a savings account transaction", operationId = "createSavingsAccountTransaction")
    @AlternativeOperationId("transaction_2")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountTransactionsRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountTransactionsResponse.class)))
    public CommandProcessingResult transaction(@PathParam("savingsId") final Long savingsId,
            @QueryParam("command") final String commandParam, final String apiRequestBodyAsJson) {
        return transaction(savingsId, null, commandParam, apiRequestBodyAsJson);
    }

    @POST
    @Path("external-id/{savingsExternalId}/transactions")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Create a savings account transaction", operationId = "createSavingsAccountTransactionBySavingsExternalId")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountTransactionsRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountTransactionsResponse.class)))
    public CommandProcessingResult transaction(@PathParam("savingsExternalId") final String savingsExternalId,
            @QueryParam("command") final String commandParam, final String apiRequestBodyAsJson) {
        return transaction(null, savingsExternalId, commandParam, apiRequestBodyAsJson);
    }

    private CommandProcessingResult transaction(final Long savingsId, final String savingsExternalIdStr, final String commandParam,
            final String apiRequestBodyAsJson) {
        final Long resolvedSavingsId = getResolvedSavingsId(savingsId, ExternalIdFactory.produce(savingsExternalIdStr));
        final CommandWrapperBuilder builder = new CommandWrapperBuilder().withJson(apiRequestBodyAsJson);

        final CommandWrapper commandRequest = switch (StringUtils.trimToEmpty(commandParam)) {
            case "deposit" -> builder.savingsAccountDeposit(resolvedSavingsId).build();
            case "gsimDeposit" -> builder.gsimSavingsAccountDeposit(resolvedSavingsId).build();
            case "withdrawal" -> builder.savingsAccountWithdrawal(resolvedSavingsId).build();
            case "force-withdrawal" -> builder.savingsAccountForceWithdrawal(resolvedSavingsId).build();
            case "postInterestAsOn" -> builder.savingsAccountInterestPosting(resolvedSavingsId).build();
            case SavingsApiConstants.COMMAND_HOLD_AMOUNT -> builder.holdAmount(resolvedSavingsId).build();
            default -> throw new UnrecognizedQueryParamException("command", commandParam, "deposit", "withdrawal", "force-withdrawal",
                    SavingsApiConstants.COMMAND_HOLD_AMOUNT);
        };

        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }

    @POST
    @Path("{savingsId}/transactions/{transactionId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Undo/Reverse/Modify/Release Amount transaction API", operationId = "adjustSavingsAccountTransaction", description = "Undo/Reverse/Modify/Release Amount transaction API\n\n"
            + "Example Requests:\n" + "\n" + "\n" + "savingsaccounts/{savingsId}/transactions/{transactionId}?command=reverse\n" + "\n"
            + "Accepted command = undo, reverse, modify, releaseAmount")
    @AlternativeOperationId("adjustTransaction_1")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountBulkReversalTransactionsRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    public CommandProcessingResult adjustTransaction(@PathParam("savingsId") final Long savingsId,
            @PathParam("transactionId") final Long transactionId, @QueryParam("command") final String commandParam,
            final String apiRequestBodyAsJson) {
        return adjustTransaction(savingsId, null, transactionId, null, commandParam, apiRequestBodyAsJson);
    }

    @POST
    @Path("external-id/{savingsExternalId}/transactions/{transactionId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Undo/Reverse/Modify/Release Amount transaction API", operationId = "adjustSavingsAccountTransactionBySavingsExternalId", description = "Undo/Reverse/Modify/Release Amount transaction API\n\n"
            + "Example Requests:\n" + "\n" + "\n"
            + "savingsaccounts/external-id/{savingsExternalId}/transactions/{transactionId}?command=reverse\n" + "\n"
            + "Accepted command = undo, reverse, modify, releaseAmount")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountBulkReversalTransactionsRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    public CommandProcessingResult adjustTransaction(@PathParam("savingsExternalId") final String savingsExternalId,
            @PathParam("transactionId") final Long transactionId, @QueryParam("command") final String commandParam,
            final String apiRequestBodyAsJson) {
        return adjustTransaction(null, savingsExternalId, transactionId, null, commandParam, apiRequestBodyAsJson);
    }

    private CommandProcessingResult adjustTransaction(final Long savingsId, final String savingsExternalIdStr, final Long transactionId,
            final String transactionExternalIdStr, final String commandParam, final String apiRequestBodyAsJson) {
        final Long resolvedSavingsId = getResolvedSavingsId(savingsId, ExternalIdFactory.produce(savingsExternalIdStr));
        final Long resolvedTransactionId = getResolvedSavingsTransactionId(resolvedSavingsId, transactionId,
                ExternalIdFactory.produce(transactionExternalIdStr));
        String jsonApiRequest = apiRequestBodyAsJson;
        if (StringUtils.isBlank(jsonApiRequest)) {
            jsonApiRequest = "{}";
        }

        final CommandWrapperBuilder builder = new CommandWrapperBuilder().withJson(jsonApiRequest);

        final CommandWrapper commandRequest = switch (StringUtils.trimToEmpty(commandParam)) {
            case SavingsApiConstants.COMMAND_UNDO_TRANSACTION ->
                builder.undoSavingsAccountTransaction(resolvedSavingsId, resolvedTransactionId).build();
            case SavingsApiConstants.COMMAND_REVERSE_TRANSACTION ->
                builder.reverseSavingsAccountTransaction(resolvedSavingsId, resolvedTransactionId).build();
            case SavingsApiConstants.COMMAND_ADJUST_TRANSACTION ->
                builder.adjustSavingsAccountTransaction(resolvedSavingsId, resolvedTransactionId).build();
            case SavingsApiConstants.COMMAND_RELEASE_AMOUNT -> builder.releaseAmount(resolvedSavingsId, resolvedTransactionId).build();
            default -> throw new UnrecognizedQueryParamException("command", commandParam, SavingsApiConstants.COMMAND_UNDO_TRANSACTION,
                    SavingsApiConstants.COMMAND_ADJUST_TRANSACTION, SavingsApiConstants.COMMAND_RELEASE_AMOUNT,
                    SavingsApiConstants.COMMAND_REVERSE_TRANSACTION);
        };

        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }

    @POST
    @Path("{savingsId}/transactions/external-id/{transactionExternalId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Undo/Reverse/Modify/Release Amount transaction API by external ID", operationId = "adjustSavingsAccountTransactionByExternalId", description = "Undo/Reverse/Modify/Release Amount transaction API by external ID\n\n"
            + "Example Requests:\n" + "\n" + "\n"
            + "savingsaccounts/{savingsId}/transactions/external-id/{transactionExternalId}?command=reverse\n" + "\n"
            + "Accepted command = undo, reverse, modify, releaseAmount")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountBulkReversalTransactionsRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    public CommandProcessingResult adjustTransaction(@PathParam("savingsId") final Long savingsId,
            @PathParam("transactionExternalId") final String transactionExternalId, @QueryParam("command") final String commandParam,
            final String apiRequestBodyAsJson) {
        return adjustTransaction(savingsId, null, null, transactionExternalId, commandParam, apiRequestBodyAsJson);
    }

    @POST
    @Path("external-id/{savingsExternalId}/transactions/external-id/{transactionExternalId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Undo/Reverse/Modify/Release Amount transaction API by external ID", operationId = "adjustSavingsAccountTransactionBySavingsAndTransactionExternalId", description = "Undo/Reverse/Modify/Release Amount transaction API by external ID\n\n"
            + "Example Requests:\n" + "\n" + "\n"
            + "savingsaccounts/external-id/{savingsExternalId}/transactions/external-id/{transactionExternalId}?command=reverse\n" + "\n"
            + "Accepted command = undo, reverse, modify, releaseAmount")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SavingsAccountTransactionsApiResourceSwagger.PostSavingsAccountBulkReversalTransactionsRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    public CommandProcessingResult adjustTransaction(@PathParam("savingsExternalId") final String savingsExternalId,
            @PathParam("transactionExternalId") final String transactionExternalId, @QueryParam("command") final String commandParam,
            final String apiRequestBodyAsJson) {
        return adjustTransaction(null, savingsExternalId, null, transactionExternalId, commandParam, apiRequestBodyAsJson);
    }

    private Long getResolvedSavingsId(final Long savingsId, final ExternalId savingsExternalId) {
        Long resolvedSavingsId = savingsId;
        if (resolvedSavingsId == null) {
            savingsExternalId.throwExceptionIfEmpty();
            resolvedSavingsId = this.savingsAccountReadPlatformService.retrieveAccountIdByExternalId(savingsExternalId);
            if (resolvedSavingsId == null) {
                throw new SavingsAccountNotFoundException(savingsExternalId.getValue());
            }
        }
        return resolvedSavingsId;
    }

    private Long getResolvedSavingsTransactionId(final Long resolvedSavingsId, final Long transactionId,
            final ExternalId externalTransactionId) {
        Long resolvedTransactionId = transactionId;
        if (resolvedTransactionId == null) {
            externalTransactionId.throwExceptionIfEmpty();
            resolvedTransactionId = this.savingsAccountReadPlatformService.retrieveSavingsTransactionIdByExternalId(externalTransactionId);
            if (resolvedTransactionId == null) {
                throw new SavingsAccountTransactionNotFoundException(resolvedSavingsId, externalTransactionId);
            }
        }
        return resolvedTransactionId;
    }
}
