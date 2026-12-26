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
package org.apache.fineract.infrastructure.hooks.api;

import java.util.Set;

public final class HookApiConstants {

    private HookApiConstants() {}

    public static final String webTemplateName = "Web";

    public static final String elasticSearchTemplateName = "Elastic Search";

    public static final String httpSMSTemplateName = "Message Gateway";

    public static final String smsTemplateName = "SMS Bridge";

    public static final String payloadURLName = "Payload URL";

    public static final String contentTypeName = "Content Type";

    public static final String smsProviderName = "SMS Provider";

    public static final String smsProviderAccountIdName = "SMS Provider Account Id";

    public static final String smsProviderTokenIdName = "SMS Provider Token";

    public static final String phoneNumberName = "Phone Number";

    public static final String apiKeyName = "Api Key";

    public static final Set<String> secretFieldNames = Set.of(smsProviderTokenIdName, apiKeyName);

    public static boolean isSecretField(final String fieldName) {
        return secretFieldNames.stream().anyMatch(name -> name.equalsIgnoreCase(fieldName));
    }

    public static final String SMSProviderIdParamName = "SMS Provider Id";
}
