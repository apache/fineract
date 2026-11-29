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
package org.apache.fineract.command.jdbc.store.mapping;

import static org.apache.fineract.command.core.CommandConstants.COMMAND_JSON_CLASS_ATTRIBUTE;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;

@Slf4j
@RequiredArgsConstructor
@Component
public final class JsonCommandMapper {

    private final ObjectMapper mapper;

    @SuppressWarnings("unchecked")
    public <T> T map(JsonNode source) {
        if (source == null) {
            return null;
        }

        var typeName = source.get(COMMAND_JSON_CLASS_ATTRIBUTE).asString();

        try {
            // ClassUtils also resolves the canonical name of a nested type, which is what rows written before the
            // binary name was recorded carry
            return (T) mapper.convertValue(source, ClassUtils.forName(typeName, JsonCommandMapper.class.getClassLoader()));
        } catch (Exception e) {
            // returning null here would answer a repeated request with an empty body rather than with the answer it
            // was given the first time, and say so only in the log
            throw new IllegalStateException("Cannot rehydrate a stored command result of type " + typeName, e);
        }
    }

    public JsonNode map(Object source) {
        if (source == null) {
            return null;
        }

        var json = mapper.convertValue(source, ObjectNode.class);

        // the binary name, not the canonical one: for a nested type the two differ, and only the binary name loads
        json.set(COMMAND_JSON_CLASS_ATTRIBUTE, new StringNode(source.getClass().getName()));

        return json;
    }
}
