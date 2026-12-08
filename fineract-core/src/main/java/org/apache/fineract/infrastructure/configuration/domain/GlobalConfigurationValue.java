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
package org.apache.fineract.infrastructure.configuration.domain;

/**
 * Implemented by enums that enumerate the allowed {@code stringValue}s of a global configuration; see
 * {@link GlobalConfigurationAllowedValues}.
 */
public interface GlobalConfigurationValue {

    /**
     * Returns the canonical spelling of the value, as the update API stores it in {@code c_configuration.string_value}.
     *
     * @return the canonical spelling of the value
     */
    String getValue();
}
