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
package org.apache.fineract.useradministration.domain;

import java.util.Collection;
import org.apache.fineract.infrastructure.security.domain.PlatformUserRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, Long>, JpaSpecificationExecutor<AppUser>, PlatformUserRepository {

    @Override
    @Query("""
            select distinct appUser from AppUser appUser
            join fetch appUser.office
            left join fetch appUser.roles role
            left join fetch role.permissions
            where appUser.username = :username and appUser.deleted = :deleted and appUser.enabled = :enabled
            """)
    AppUser findByUsernameAndDeletedAndEnabled(@Param("username") String username, @Param("deleted") boolean deleted,
            @Param("enabled") boolean enabled);

    @Query("Select appUser from AppUser appUser where appUser.username = :username")
    AppUser findAppUserByName(@Param("username") String username);

    Collection<AppUser> findByOfficeId(Long officeId);

    /**
     * Writes the unlocked state to the database, whatever is stored there. Saving the entity is not enough: it only
     * writes the values that changed since the user was read, so an account that a failed login locked in the meantime
     * would stay locked.
     */
    @Modifying(flushAutomatically = true)
    @Query("update AppUser appUser set appUser.accountNonLocked = true, appUser.failedLoginAttempts = 0 where appUser.id = :id")
    void unlock(@Param("id") Long id);

    @Query("Select appUser from AppUser appUser where appUser.email = :email and appUser.enabled = true and appUser.deleted = false")
    AppUser findActiveUserByEmail(@Param("email") String email);
}
