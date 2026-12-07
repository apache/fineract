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
package org.apache.fineract.template.domain;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.google.gson.annotations.SerializedName;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

@JsonSerialize(using = TemplateEntitySerializer.class)
public enum TemplateEntity {

    @SerializedName("client")
    CLIENT(0, "client"), @SerializedName("loan")
    LOAN(1, "loan");

    private static final Map<Integer, TemplateEntity> BY_ID = Arrays.stream(values())
            .collect(Collectors.toMap(TemplateEntity::getId, v -> v));

    private final int id;
    private final String name;

    TemplateEntity(final int id, final String name) {
        this.id = id;
        this.name = name;
    }

    public String getName() {
        return this.name;
    }

    public int getId() {
        return this.id;
    }

    public static TemplateEntity fromInt(final int id) {
        TemplateEntity entity = BY_ID.get(id);
        if (entity == null) {
            throw new IllegalArgumentException("Unknown template entity id: " + id);
        }
        return entity;
    }
}
