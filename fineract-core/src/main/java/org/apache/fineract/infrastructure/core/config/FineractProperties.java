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

package org.apache.fineract.infrastructure.core.config;

import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.security.domain.OidcFederationType;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "fineract")
public class FineractProperties {

    private String nodeId;

    private String idempotencyKeyHeaderName;

    private boolean idempotencyKeyValidationEnabled;

    private Boolean insecureHttpClient;
    private long clientConnectTimeout;
    private long clientReadTimeout;
    private long clientWriteTimeout;

    private FineractTenantProperties tenant;

    private FineractModeProperties mode;

    private FineractLiquibaseProperties liquibase;

    private FineractCorrelationProperties correlation;

    private FineractIpTrackingProperties ipTracking;

    private FineractPartitionedJob partitionedJob;

    private FineractRemoteJobMessageHandlerProperties remoteJobMessageHandler;

    private FineractEventsProperties events;

    private FineractTaskExecutor taskExecutor;

    private FineractContentProperties content;

    private FineractReportProperties report;

    private FineractJobProperties job;

    private FineractTemplateProperties template;
    private FineractJpaProperties jpa;

    private FineractDatabaseProperties database;
    private FineractQueryProperties query;
    private FineractHooksProperties hooks;
    private FineractApiProperties api;
    private FineractSecurityProperties security;

    private FineractNotificationProperties notification;

    private FineractLoanProperties loan;

    private FineractSamplingProperties sampling;

    private FineractModulesProperties module;

    private FineractSqlValidationProperties sqlValidation;
    private FineractInputValidationProperties inputValidation;
    private FineractPhoneProperties phone;

    private FineractCache cache;

    private RetryProperties retry;

    private FineractCommandProperties command;

    private FineractDefaultValues defaults;

    @Getter
    @Setter
    public static class FineractTenantProperties {

        private String host;
        private Integer port;
        private String username;
        private String password;
        private String parameters;
        private String timezone;
        private String identifier;
        private String name;
        private String description;
        private String masterPassword;
        private String encryption;

        private String readOnlyHost;
        private Integer readOnlyPort;
        private String readOnlyUsername;
        private String readOnlyPassword;
        private String readOnlyParameters;
        private String readOnlyName;

        private FineractConfigProperties config;
    }

    /**
     * Configuration properties to override configurations stored in the tenants database
     */
    @Getter
    @Setter
    public static class FineractConfigProperties {

        private int minPoolSize;
        private int maxPoolSize;
        private long leakDetectionThreshold;

        public boolean isMinPoolSizeSet() {
            return minPoolSize != -1;
        }

        public boolean isMaxPoolSizeSet() {
            return maxPoolSize != -1;
        }

        public boolean isLeakDetectionThresholdSet() {
            return leakDetectionThreshold > 0;
        }
    }

    @Getter
    @Setter
    public static class FineractModeProperties {

        private boolean readEnabled;
        private boolean writeEnabled;
        private boolean batchWorkerEnabled;
        private boolean batchManagerEnabled;

        public boolean isReadOnlyMode() {
            return readEnabled && !writeEnabled && !batchWorkerEnabled && !batchManagerEnabled;
        }
    }

    @Getter
    @Setter
    public static class FineractLiquibaseProperties {

        /**
         * The Liquibase changesets that Liquibase records as MARK_RAN and does not run. The format of each changeset is
         * {@code <file path>::<changeset id>::<author>}.
         */
        private List<String> skipChangesets = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class FineractCorrelationProperties {

        private boolean enabled;
        private String headerName;
    }

    @Getter
    @Setter
    public static class FineractIpTrackingProperties {

        private boolean enabled;
    }

    @Getter
    @Setter
    public static class FineractPartitionedJob {

        // TODO should be used without wrapper class
        private List<PartitionedJobProperty> partitionedJobProperties;
    }

    @Getter
    @Setter
    public static class PartitionedJobProperty {

        private String jobName;
        private Integer chunkSize;
        private Integer partitionSize;
        // No thread-pool settings here on purpose. COB item processing is sequential by construction - the worker
        // steps register no task executor at all - because concurrent item processing takes COB business step writes
        // out of the chunk transaction (see FINERACT-2621). Exposing a pool size would offer an override for a
        // correctness invariant, so the knob does not exist. Scale via partition-size and worker instances.
        // No retry limit either: Spring Batch 6 retries an item inside the chunk transaction it failed in, which a COB
        // failure has already marked rollback-only, so a retry cannot succeed and one that seems to loses the chunk.
        // See StepRetryPolicyFactory#noRetryPolicy.
        private Integer pollInterval;
        /**
         * Maximum number of skipped items tolerated per step execution (per partition). Independent of chunk size on
         * purpose - deriving it from chunk-size made fault tolerance a side effect of a sizing knob. Falls back to
         * {@code chunkSize + 1} when unset, which is the historical behaviour.
         */
        private Integer skipLimit;

    }

    @Getter
    @Setter
    public static class FineractRemoteJobMessageHandlerProperties {

        private FineractRemoteJobMessageHandlerSpringEventsProperties springEvents;
        private FineractRemoteJobMessageHandlerJmsProperties jms;
        private FineractRemoteJobMessageHandlerKafkaProperties kafka;
    }

    @Getter
    @Setter
    public static class FineractRemoteJobMessageHandlerSpringEventsProperties {

        private boolean enabled;
    }

    @Getter
    @Setter
    public static class FineractRemoteJobMessageHandlerJmsProperties {

        private boolean enabled;
        private String requestQueueName;
        private String brokerUrl;
        private String brokerUsername;
        private String brokerPassword;

        public boolean isBrokerPasswordProtected() {
            return StringUtils.isNotBlank(brokerUsername) || StringUtils.isNotBlank(brokerPassword);
        }
    }

    @Getter
    @Setter
    public static class FineractRemoteJobMessageHandlerKafkaProperties {

        private boolean enabled;
        private String bootstrapServers;
        private KafkaTopicProperties topic;
        private KafkaConsumerProperties consumer;
        private KafkaProperties producer;
        private KafkaProperties admin;
    }

    @Getter
    @Setter
    public static class KafkaTopicProperties {

        private boolean autoCreate;
        private String name;
        private int replicas;
        private int partitions;
    }

    @Getter
    @Setter
    public static class KafkaConsumerProperties extends KafkaProperties {

        private String groupId;
    }

    @Getter
    @Setter
    @Slf4j
    public static class KafkaProperties {

        private String extraPropertiesKeyValueSeparator;
        private String extraPropertiesSeparator;
        private String extraProperties;

        public Map<String, String> getExtraPropertiesMap() {
            Map<String, String> map = new HashMap<>();
            if (StringUtils.isNotEmpty(getExtraProperties()) && validateSeparators()) {
                String[] lines = StringUtils.split(getExtraProperties(), extraPropertiesSeparator);
                Arrays.stream(lines).forEach(line -> {
                    String[] keyAndValue = StringUtils.split(line, extraPropertiesKeyValueSeparator);
                    if (keyAndValue.length == 2) {
                        map.put(keyAndValue[0], keyAndValue[1]);
                    } else {
                        log.warn("Invalid property: {}", line);
                    }

                });
            }
            return map;
        }

        private boolean validateSeparators() {
            boolean valid = (StringUtils.isNotEmpty(extraPropertiesSeparator) && extraPropertiesSeparator.length() == 1
                    && StringUtils.isNotEmpty(extraPropertiesKeyValueSeparator) && extraPropertiesKeyValueSeparator.length() == 1
                    && !extraPropertiesSeparator.equals(extraPropertiesKeyValueSeparator));
            if (!valid) {
                log.warn("Invalid KafkaProperties configuration, lineSeparator '{}' and keyValueSeparator '{}'", extraPropertiesSeparator,
                        extraPropertiesKeyValueSeparator);
            }
            return valid;
        }
    }

    @Getter
    @Setter
    public static class FineractEventsProperties {

        private FineractExternalEventsProperties external;
    }

    @Getter
    @Setter
    public static class FineractTaskExecutor {

        private int defaultTaskExecutorCorePoolSize;
        private int defaultTaskExecutorMaxPoolSize;
        private int tenantUpgradeTaskExecutorCorePoolSize;
        private int tenantUpgradeTaskExecutorMaxPoolSize;
        private int tenantUpgradeTaskExecutorQueueCapacity;
    }

    @Getter
    @Setter
    public static class FineractExternalEventsProperties {

        private boolean enabled;
        private FineractExternalEventsProducerProperties producer;
        private int partitionSize;
        private int threadPoolCorePoolSize;
        private int threadPoolMaxPoolSize;
        private int threadPoolQueueCapacity;
    }

    @Getter
    @Setter
    public static class FineractExternalEventsProducerProperties {

        private FineractExternalEventsProducerJmsProperties jms;
        private FineractExternalEventsProducerKafkaProperties kafka;
    }

    @Getter
    @Setter
    public static class FineractExternalEventsProducerJmsProperties {

        private boolean enabled;
        private String eventQueueName;
        private String eventTopicName;
        private String brokerUrl;
        private String brokerUsername;
        private String brokerPassword;
        private int producerCount;
        private boolean asyncSendEnabled;
        private int threadPoolTaskExecutorCorePoolSize;
        private int threadPoolTaskExecutorMaxPoolSize;

        public boolean isBrokerPasswordProtected() {
            return StringUtils.isNotBlank(brokerUsername) || StringUtils.isNotBlank(brokerPassword);
        }
    }

    @Getter
    @Setter
    public static class FineractExternalEventsProducerKafkaProperties {

        private boolean enabled;
        private String bootstrapServers;
        private KafkaTopicProperties topic;
        private KafkaProperties producer;
        private KafkaProperties admin;
        private int timeoutInSeconds;
    }

    @Getter
    @Setter
    public static class FineractContentProperties {

        private boolean regexWhitelistEnabled;
        private List<String> regexWhitelist;
        private boolean mimeWhitelistEnabled;
        private List<String> mimeWhitelist;
        private Integer defaultBufferSize;
        private FineractContentFilesystemProperties filesystem;
        private FineractContentS3Properties s3;
    }

    @Getter
    @Setter
    public static class FineractContentFilesystemProperties {

        private Boolean enabled;
        private String rootFolder;
    }

    @Getter
    @Setter
    public static class FineractContentS3Properties {

        private Boolean enabled;
        private String bucketName;
        private String accessKey;
        private String secretKey;
        private String region;
        private String endpoint;
        private Boolean pathStyleAddressingEnabled;
    }

    @Getter
    @Setter
    public static class FineractReportProperties {

        private FineractExportProperties export;
    }

    @Getter
    @Setter
    public static class FineractExportProperties {

        private FineractExportS3Properties s3;
    }

    @Getter
    @Setter
    public static class FineractExportS3Properties {

        private String bucketName;
        private Boolean enabled;
    }

    @Getter
    @Setter
    public static class FineractJobProperties {

        private int stuckRetryThreshold;
        private Duration stuckPartitionTimeout;
        private boolean loanCobEnabled;
        private FineractJournalEntryAggregationProperties journalEntryAggregation;
        private int retainedEarningChunkSize;
        private boolean executeMissedRuns;
        private boolean resetSchedulerOnBootupEnabled = true;
    }

    @Getter
    @Setter
    public static class FineractJournalEntryAggregationProperties {

        private Integer excludeRecentNDays;
        private boolean enabled;
        private Integer chunkSize;
    }

    @Getter
    @Setter
    public static class FineractTemplateProperties {

        private boolean regexWhitelistEnabled;
        private List<String> regexWhitelist;
    }

    @Getter
    @Setter
    public static class FineractJpaProperties {

        private boolean statementLoggingEnabled;
        private int expressionQueryCacheMaxSize;
        private int updateCallCacheMaxSize;
    }

    @Getter
    @Setter
    public static class FineractDatabaseProperties {

        private String defaultMasterPassword;
    }

    @Getter
    @Setter
    public static class FineractQueryProperties {

        private int inClauseParameterSizeLimit;
    }

    @Getter
    @Setter
    public static class FineractHooksProperties {

        private boolean allowPrivateAddresses;
    }

    @Getter
    @Setter
    public static class FineractApiProperties {

        private FineractBodyItemSizeLimitProperties bodyItemSizeLimit;
    }

    @Getter
    @Setter
    public static class FineractBodyItemSizeLimitProperties {

        private int inlineLoanCob;
    }

    @Getter
    @Setter
    public static class FineractNotificationProperties {

        private UserNotificationSystemProperties userNotificationSystem;
    }

    @Getter
    @Setter
    public static class UserNotificationSystemProperties {

        private boolean enabled;
    }

    @Getter
    @Setter
    public static class FineractLoanProperties {

        private FineractTransactionProcessorProperties transactionProcessor;
        private String statusChangeHistoryStatuses;
    }

    @Getter
    @Setter
    public static class FineractTransactionProcessorProperties {

        private FineractTransactionProcessorItemProperties creocore;
        private FineractTransactionProcessorItemProperties earlyRepayment;
        private FineractTransactionProcessorItemProperties mifosStandard;
        private FineractTransactionProcessorItemProperties heavensFamily;
        private FineractTransactionProcessorItemProperties interestPrincipalPenaltiesFees;
        private FineractTransactionProcessorItemProperties principalInterestPenaltiesFees;
        private FineractTransactionProcessorItemProperties rbiIndia;
        private FineractTransactionProcessorItemProperties duePenaltyFeeInterestPrincipalInAdvancePrincipalPenaltyFeeInterest;
        private FineractTransactionProcessorItemProperties duePenaltyInterestPrincipalFeeInAdvancePenaltyInterestPrincipalFee;
        private FineractTransactionProcessorItemProperties advancedPaymentStrategy;
        private boolean errorNotFoundFail;
    }

    @Getter
    @Setter
    public static class FineractSecurityProperties {

        private FineractSecurityBasicAuth basicauth;
        private FineractSecurityTwoFactorAuth twoFactor;
        private FineractSecurityHsts hsts;
        private FineractSecurityOAuth2Properties oauth2;
        private FineractSecurityOidcFederationProperties oidcFederation;
        private CorsProperties cors;

        public void set2fa(FineractSecurityTwoFactorAuth twoFactor) {
            this.twoFactor = twoFactor;
        }

        @Getter
        @Setter
        public static class FineractSecurityOAuth2Properties {

            private boolean enabled;
            private ClientProperties client;

            @Getter
            @Setter
            public static class ClientProperties implements Serializable {

                @Serial
                private static final long serialVersionUID = 1L;
                private Map<String, Registration> registrations = new HashMap<>();

                @Getter
                @Setter
                public static final class Registration implements Serializable {

                    @Serial
                    private static final long serialVersionUID = 1L;
                    private String clientId;
                    private List<String> scopes = new ArrayList<>();
                    private List<String> authorizationGrantTypes = new ArrayList<>();
                    private List<String> redirectUris = new ArrayList<>();
                    private boolean requireAuthorizationConsent = true;
                }
            }
        }

        @Getter
        @Setter
        public static class FineractSecurityOidcFederationProperties {

            private boolean enabled;
            // JWT claim name used to resolve the Fineract tenant ID.
            // Falls back to HTTP header / query param if absent.
            private String tenantClaimName = "fineract_tenant";
            // Claim used as the Fineract username. Common values: preferred_username, email, sub.
            private String usernameClaim = "preferred_username";
            // When true, creates a Fineract AppUser on first successful OIDC login.
            private boolean autoCreateUser = false;
            // Comma-separated role names assigned to auto-created users.
            private String defaultRoles = "";
            // Audience a token must name in its aud claim. Empty: the audience is not checked.
            private String audience = "";
            // Controls the RP-Initiated Logout URL format.
            // Values: keycloak | azure_ad | okta | auth0 | generic (default)
            private OidcFederationType provider = OidcFederationType.GENERIC;
            // Redirect URI sent to the IdP after successful logout.
            private String postLogoutRedirectUri;
            // Static per-issuer tenant mapping (YAML fallback).
            // Used when the master DB has no m_tenant_oidc_config record for an incoming issuer.
            // Priority: DB config > issuers[] > tenantClaimName claim.
            private List<OidcIssuerProperties> issuers = new ArrayList<>();

            @Getter
            @Setter
            public static class OidcIssuerProperties {

                // Exact value expected in the JWT 'iss' claim.
                private String issuerUri;
                // Fineract tenant identifier this issuer maps to.
                private String tenantId;
                // Optional: if absent, derived from issuerUri via OIDC discovery.
                private String jwksUri;
                // Optional: per-issuer override for the username claim.
                private String usernameClaim;
                // Optional: per-issuer override for the audience.
                private String audience;
                // Optional: claim holding the names of the user's Fineract roles: a list, or a comma-separated
                // string; a dotted name reaches into nested claims (realm_access.roles). When set, a token of this
                // issuer that carries the claim decides the user's roles whenever it is resolved to a user: at every
                // browser login, and on every request with a Bearer token. Absent: roles are managed in Fineract.
                private String rolesClaim;
                // Optional: the only roles a token of this issuer may grant or remove. Empty: every role.
                private List<String> managedRoles = new ArrayList<>();
            }
        }

        @Getter
        @Setter
        public static class FineractSecurityBasicAuth {

            private boolean enabled;
        }

        @Getter
        @Setter
        public static class FineractSecurityTwoFactorAuth {

            private boolean enabled;
        }

        @Getter
        @Setter
        public static class FineractSecurityHsts {

            private boolean enabled;
        }
    }

    @Getter
    @Setter
    public static class FineractTransactionProcessorItemProperties {

        private boolean enabled;
    }

    @Getter
    @Setter
    public static class FineractSamplingProperties {

        private boolean enabled;
        private int samplingRate;
        private String sampledClasses;
        private int resetPeriodSec;
    }

    @Getter
    @Setter
    public static class FineractModulesProperties {

        private FineractInvestorModuleProperties investor;
        private FineractLoanOriginationModuleProperties loanOrigination;
    }

    @Getter
    @Setter
    public static class FineractInvestorModuleProperties extends AbstractFineractModuleProperties {

    }

    @Getter
    @Setter
    public static class FineractLoanOriginationModuleProperties extends AbstractFineractModuleProperties {

    }

    @Getter
    @Setter
    public static class FineractSqlValidationProperties {

        private List<FineractSqlValidationPatternProperties> patterns;
        private List<FineractSqlValidationProfileProperties> profiles;
    }

    @Getter
    @Setter
    public static class FineractSqlValidationProfileProperties {

        private String name;
        private String description;
        private List<FineractSqlValidationPatternReferenceProperties> patternRefs;
        private Boolean enabled = true;
    }

    @Getter
    @Setter
    public static class FineractSqlValidationPatternReferenceProperties {

        private String name;
        private Integer order;
    }

    @Getter
    @Setter
    public static class FineractSqlValidationPatternProperties {

        private String name;
        private String pattern;
    }

    @Getter
    @Setter
    public static class FineractInputValidationProperties {

        private List<FineractInputValidationPatternProperties> patterns;
        private List<FineractInputValidationProfileProperties> profiles;
    }

    @Getter
    @Setter
    public static class FineractInputValidationProfileProperties {

        private String name;
        private String description;
        private List<FineractInputValidationPatternReferenceProperties> patternRefs;
        private Boolean enabled = true;
    }

    @Getter
    @Setter
    public static class FineractInputValidationPatternReferenceProperties {

        private String name;
        private Integer order;
    }

    @Getter
    @Setter
    public static class FineractInputValidationPatternProperties {

        private String name;
        private String pattern;
    }

    @Getter
    @Setter
    public static class FineractPhoneProperties {

        private String regex = "^\\+?[0-9]{7,15}$";
    }

    @Getter
    @Setter
    public static class FineractCache {

        private FineractCacheDetails defaultTemplate;
        private Map<String, FineractCacheDetails> customTemplates = new HashMap<>();
    }

    @Getter
    @Setter
    public static class FineractCacheDetails {

        private Duration ttl;
        private Integer maximumEntries;
    }

    /**
     * The part of {@code fineract.command.*} that the legacy command processing reads. The rest of that tree is bound
     * by the properties classes of the command modules.
     */
    @Getter
    @Setter
    public static class FineractCommandProperties {

        private FineractCommandIdempotencyProperties idempotency;
    }

    @Getter
    @Setter
    public static class FineractCommandIdempotencyProperties {

        /**
         * {@code fineract.command.idempotency.claim-timeout}: how long a command may stay under processing before a
         * repeat of its idempotency key is refused. Zero or empty switches the timeout off.
         */
        private Duration claimTimeout;
    }

    @Setter
    @Getter
    public static class RetryProperties {

        private InstancesProperties instances;

        @Setter
        @Getter
        public static class InstancesProperties {

            private ExecuteCommandProperties executeCommand;

            /**
             * Pacing of the inline COB retry. It has no {@code retryExceptions}: an inline COB failure is recorded on
             * the account lock, which makes that lock overrulable, so the next attempt can take the accounts over and
             * re-run the job whatever went wrong - there is no failure there that is worth singling out as final.
             */
            private RetryInstanceProperties inlineCob;

            @Getter
            @Setter
            public static class RetryInstanceProperties {

                private Integer maxAttempts;
                private Boolean enableExponentialBackoff;
                private Double exponentialBackoffMultiplier;
                private Duration waitDuration;

            }

            @Getter
            @Setter
            public static class ExecuteCommandProperties extends RetryInstanceProperties {

                private Class<? extends Throwable>[] retryExceptions;

            }
        }
    }

    @Getter
    @Setter
    public static class CorsProperties {

        private boolean enabled;
        private List<String> allowedOriginPatterns;
        private List<String> allowedMethods;
        private List<String> allowedHeaders;
        private List<String> exposedHeaders;
        private boolean allowCredentials;
    }

    @Getter
    @Setter
    public static class FineractDefaultValues {

        private Long officeId;
    }
}
