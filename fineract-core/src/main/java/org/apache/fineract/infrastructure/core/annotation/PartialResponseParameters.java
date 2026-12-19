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
package org.apache.fineract.infrastructure.core.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the response parameters a resource method supports in a partial response ({@code ?fields=a,b}).
 *
 * <p>
 * It carries the set the GSON based serialization used to receive as {@code supportedResponseParameters}: a requested
 * field outside the set is rejected, and a supported field that was not requested is dropped from the response. Without
 * this annotation a partial response keeps only the requested names.
 *
 * <p>
 * It can be declared on the resource class, which applies it to every method, and a method can declare its own set to
 * override the one on the class.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface PartialResponseParameters {

    /**
     * Request property through which a resource method can declare the supported parameters of the response it is
     * returning, when they depend on the request. It takes precedence over {@link PartialResponseParameters}.
     */
    String SUPPORTED_PARAMETERS_PROPERTY = PartialResponseParameters.class.getName() + ".supportedParameters";

    String[] value();
}
