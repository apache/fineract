#
# Licensed to the Apache Software Foundation (ASF) under one
# or more contributor license agreements. See the NOTICE file
# distributed with this work for additional information
# regarding copyright ownership. The ASF licenses this file
# to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance
# with the License. You may obtain a copy of the License at
#
# http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing,
# software distributed under the License is distributed on an
# "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
# KIND, either express or implied. See the License for the
# specific language governing permissions and limitations
# under the License.
#

Feature: Core Infrastructure

  @infrastructure
  Scenario: Verify that schema migration is not executed when set to disabled
    Given Liquibase is disabled with a default tenant
    When The database migration process is executed
    Then The database migration did not do anything

  @infrastructure
  Scenario: Verify that schema migration is not executed when the Fineract instance is a read instance
    Given Set every Fineract instance type to false
    Given Fineract instance is a read instance
    Given Liquibase is enabled with a default tenant
    When The database migration process is executed
    Then The database migration did not do anything, because it is not a write instance

  @infrastructure
  Scenario: Verify that schema migration is not executed when the Fineract instance is a batch instance
    Given Set every Fineract instance type to false
    Given Fineract instance is a batch manager instance
    Given Liquibase is enabled with a default tenant
    When The database migration process is executed
    Then The database migration did not do anything, because it is not a write instance

  @infrastructure
  Scenario: Verify that schema migration works from scratch
    Given Set every Fineract instance type to false
    Given Fineract instance is a write instance
    Given Liquibase is enabled with a default tenant
    Given Liquibase runs the very first time for the tenant store
    Given Liquibase runs the very first time for the default tenant
    When The database migration process is executed
    Then The tenant store and the default tenant gets upgraded from scratch

  @infrastructure
  Scenario: Verify that schema migration fails when the tenant store was last migrated with Flyway
    Given Liquibase is enabled with a default tenant
    Given The tenant store database was last migrated with Flyway
    When The database migration process is executed
    Then The tenant store upgrade fails with a schema upgrade needed

  @infrastructure
  Scenario: Verify that schema migration fails when the default tenant was last migrated with Flyway
    Given Liquibase is enabled with a default tenant
    Given The default tenant database was last migrated with Flyway
    When The database migration process is executed
    Then The default tenant upgrade fails with a schema upgrade needed

  @infrastructure
  Scenario: Verify that no database is upgraded when one of them is not on the previous release
    Given Liquibase is enabled with a default tenant
    Given The databases are not on the previous release
    When The database migration process is executed
    Then No database is upgraded

  @infrastructure
  Scenario Outline: Verify empty multi exceptions
    Given A multi exception with exceptions <exception1> and <exception2>
    Then A <expected> should be thrown

    Examples:
      | exception1                         | exception2                      | expected                                                         |
      |                                    |                                 | java.lang.IllegalArgumentException                               |
      | java.lang.IllegalArgumentException | java.lang.IllegalStateException | org.apache.fineract.infrastructure.core.exception.MultiException |
