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
package org.apache.fineract.infrastructure.hooks.event;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Masks sensitive fields of a webhook payload.
 */
@Slf4j
public final class HookPayloadRedactor {

    static final String MASK = "***";

    private static final Set<String> SENSITIVE_NAMES = Set.of("authorization", "pin", "otp", "credentials");

    private static final Set<String> SENSITIVE_KEYS = Set.of("apikey", "appkey", "accesskey", "serverkey", "subscriptionkey");

    /** Settings are sent as a pair: one field holds the name of the setting, the field "value" holds its value. */
    private static final Set<String> SETTING_NAMES = Set.of("configkey", "name");

    private static final String VALUE = "value";

    private static final String PARAMETER_NAME = "parameterName";

    private static final JsonMapper MAPPER = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES).build();

    private HookPayloadRedactor() {}

    /**
     * Returns the payload with sensitive fields masked; a payload that is not JSON is replaced by an empty object.
     */
    public static String redact(final String payload) {
        if (payload == null || payload.isBlank()) {
            return payload;
        }
        try {
            final JsonNode tree = MAPPER.readTree(payload);
            mask(tree);
            return MAPPER.writeValueAsString(tree);
        } catch (JacksonException e) {
            log.warn("A webhook payload that is not JSON was replaced by an empty object");
            return "{}";
        }
    }

    /**
     * Returns the stored request with sensitive fields masked; a request without such fields, or one that is not JSON,
     * is returned as it is.
     */
    public static String maskRequest(final String request) {
        if (request == null || request.isBlank()) {
            return request;
        }
        try {
            final JsonNode tree = MAPPER.readTree(request);
            final JsonNode original = tree.deepCopy();
            mask(tree);
            return tree.equals(original) ? request : MAPPER.writeValueAsString(tree);
        } catch (JacksonException e) {
            return request;
        }
    }

    static boolean isSensitive(final String fieldName) {
        final String name = fieldName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return name.contains("password") || name.contains("secret") || name.endsWith("token")
                || SENSITIVE_KEYS.stream().anyMatch(name::endsWith) || SENSITIVE_NAMES.contains(name);
    }

    private static void mask(final JsonNode node) {
        if (node instanceof ObjectNode object) {
            if (isErrorOfSensitiveParameter(object)) {
                maskErrorValues(object);
            }
            if (isSensitiveSetting(object)) {
                object.put(VALUE, MASK);
            }
            final List<String> names = object.properties().stream().map(Map.Entry::getKey).toList();
            for (final String name : names) {
                final JsonNode value = object.get(name);
                if (isSensitive(name) && !value.isNull() && !value.isBoolean()) {
                    object.put(name, MASK);
                } else {
                    mask(value);
                }
            }
        } else if (node instanceof ArrayNode array) {
            array.forEach(HookPayloadRedactor::mask);
        }
    }

    private static boolean isSensitiveSetting(final ObjectNode object) {
        final JsonNode value = object.get(VALUE);
        return value != null && !value.isNull() && !value.isBoolean() && SETTING_NAMES.stream().map(object::get)
                .anyMatch(setting -> setting != null && setting.isString() && isSensitive(setting.asString()));
    }

    private static boolean isErrorOfSensitiveParameter(final ObjectNode object) {
        final JsonNode parameterName = object.get(PARAMETER_NAME);
        return parameterName != null && parameterName.isString() && isSensitive(parameterName.asString());
    }

    /** A validation error carries the rejected value, and the values it was compared with, in value and args. */
    private static void maskErrorValues(final ObjectNode error) {
        if (error.has("value") && !error.get("value").isNull()) {
            error.put("value", MASK);
        }
        if (error.get("args") instanceof ArrayNode args) {
            for (final JsonNode arg : args) {
                if (arg instanceof ObjectNode argument && argument.has("value") && !argument.get("value").isNull()) {
                    argument.put("value", MASK);
                }
            }
        }
    }
}
