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
package org.apache.fineract.infrastructure.survey.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.CommandWrapperBuilder;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.annotation.AlternativeOperationId;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.service.GenericDataService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.survey.data.ClientScoresOverview;
import org.apache.fineract.infrastructure.survey.data.SurveyDataTableData;
import org.apache.fineract.infrastructure.survey.service.ReadSurveyService;
import org.springframework.stereotype.Component;

/**
 * Created by Cieyou on 2/27/14.
 */
@Path("/v1/survey")
@Component
@Tag(name = "Survey", description = "")
@RequiredArgsConstructor
public class SurveyApiResource {

    private final PlatformSecurityContext context;
    private final ReadSurveyService readSurveyService;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;
    private final GenericDataService genericDataService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve surveys", operationId = "retrieveAllSurveys", description = "Retrieve surveys. This allows to retrieve the list of survey tables registered .")
    @AlternativeOperationId("retrieveSurveys")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(array = @ArraySchema(schema = @Schema(implementation = SurveyApiResourceSwagger.GetSurveyResponse.class))))
    @PartialResponseParameters({})
    public List<SurveyDataTableData> retrieveSurveys() {

        this.context.authenticatedUser().validateHasReadPermission(SurveyApiConstants.SURVEY_RESOURCE_NAME);

        return this.readSurveyService.retrieveAllSurveys();
    }

    @GET
    @Path("{surveyName}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve survey", operationId = "retrieveOneSurvey", description = "Lists a registered survey table details and the Apache Fineract Core application table they are registered to.")
    @AlternativeOperationId("retrieveSurvey")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SurveyApiResourceSwagger.GetSurveyResponse.class)))
    @PartialResponseParameters({})
    public SurveyDataTableData retrieveSurvey(@PathParam("surveyName") @Parameter(description = "surveyName") final String surveyName) {

        this.context.authenticatedUser().validateHasReadPermission(SurveyApiConstants.SURVEY_RESOURCE_NAME);

        return this.readSurveyService.retrieveSurvey(surveyName);
    }

    @POST
    @Path("{surveyName}/{apptableId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Create an entry in the survey table", operationId = "createSurveyEntry", description = "Insert and entry in a survey table (full fill the survey)."
            + "\n" + "\n" + "Refer Link for sample Body:  [ https://fineract.apache.org/docs/legacy/#survey_create ] ")
    @AlternativeOperationId("createDatatableEntry_1")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SurveyApiResourceSwagger.PostSurveySurveyNameApptableIdRequest.class)))
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SurveyApiResourceSwagger.PostSurveySurveyNameApptableIdResponse.class)))
    public CommandProcessingResult createDatatableEntry(
            @PathParam("surveyName") @Parameter(description = "surveyName") final String datatable,
            @PathParam("apptableId") @Parameter(description = "apptableId") final Long apptableId, final String apiRequestBodyAsJson) {

        final CommandWrapper commandRequest = new CommandWrapperBuilder() //
                .fullFilSurvey(datatable, apptableId) //
                .withJson(apiRequestBodyAsJson) //
                .build();

        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }

    /** FIXME Vishwas what does this API really do? ***/
    @GET
    @Path("{surveyName}/{clientId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @ApiResponse(responseCode = "default", description = "default response", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "string")))
    @PartialResponseParameters({})
    public List<ClientScoresOverview> getClientSurveyOverview(@PathParam("surveyName") final String surveyName,
            @PathParam("clientId") final Long clientId) {

        this.context.authenticatedUser().validateHasReadPermission(SurveyApiConstants.SURVEY_RESOURCE_NAME);

        return this.readSurveyService.retrieveClientSurveyScoreOverview(surveyName, clientId);
    }

    @GET
    @Path("{surveyName}/{clientId}/{entryId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @ApiResponse(responseCode = "default", description = "default response", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "string")))
    @PartialResponseParameters({})
    public String getSurveyEntry(@PathParam("surveyName") final String surveyName, @PathParam("clientId") final Long clientId,
            @PathParam("entryId") final Long entryId) {

        this.context.authenticatedUser().validateHasReadPermission(SurveyApiConstants.SURVEY_RESOURCE_NAME);

        final GenericResultsetData results = this.readSurveyService.retrieveSurveyEntry(surveyName, clientId, entryId);

        return this.genericDataService.generateJsonFromGenericResultsetData(results);

    }

    @PUT
    @Path("register/{surveyName}/{apptable}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @ApiResponse(responseCode = "default", description = "default response", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "string")))
    public CommandProcessingResult register(@PathParam("surveyName") final String datatable, @PathParam("apptable") final String apptable,
            final String apiRequestBodyAsJson) {

        final CommandWrapper commandRequest = new CommandWrapperBuilder().registerSurvey(datatable, apptable).withJson(apiRequestBodyAsJson)
                .build();

        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }

    @DELETE
    @Path("{surveyName}/{clientId}/{fulfilledId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @ApiResponse(responseCode = "default", description = "default response", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(type = "string")))
    public CommandProcessingResult deleteDatatableEntries(@PathParam("surveyName") final String surveyName,
            @PathParam("clientId") final Long clientId, @PathParam("fulfilledId") final Long fulfilledId) {

        final CommandWrapper commandRequest = new CommandWrapperBuilder() //
                .deleteDatatableEntry(surveyName, clientId, fulfilledId) //
                .build();

        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }
}
