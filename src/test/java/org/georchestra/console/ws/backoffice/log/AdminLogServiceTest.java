/*
 * Copyright (C) 2009-2025 by the geOrchestra PSC
 *
 * This file is part of geOrchestra.
 *
 * geOrchestra is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 *
 * geOrchestra is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License for more
 * details.
 *
 * You should have received a copy of the GNU General Public License along with
 * geOrchestra. If not, see <http://www.gnu.org/licenses/>.
 */
package org.georchestra.console.ws.backoffice.log;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;

import org.georchestra.console.dao.AdminLogDao;
import org.georchestra.console.dao.AdvancedDelegationDao;
import org.georchestra.console.dao.DelegationDao;
import org.georchestra.console.model.AdminLogEntry;
import org.georchestra.console.model.AdminLogType;
import org.georchestra.console.model.DelegationEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

class AdminLogServiceTest {

    private static final String DELEGATE = "test-delegate";
    private static final String TARGET = "test-user";
    private static final Set<String> TARGETS = Set.of(TARGET);

    private final AdminLogDao logDao = mock(AdminLogDao.class);
    private final AdvancedDelegationDao advancedDelegationDao = mock(AdvancedDelegationDao.class);
    private final DelegationDao delegationDao = mock(DelegationDao.class);
    private final AdminLogService service = new AdminLogService(logDao, advancedDelegationDao, delegationDao);
    private final Authentication delegate = new PreAuthenticatedAuthenticationToken(DELEGATE, null,
            AuthorityUtils.createAuthorityList("ROLE_ORGADMIN"));

    @BeforeEach
    void setUpDelegation() {
        when(delegationDao.findFirstByUid(DELEGATE))
                .thenReturn(new DelegationEntry(DELEGATE, new String[] { "org" }, new String[] { "ROLE_ALLOWED" }));
        when(advancedDelegationDao.findUsersUnderDelegation(DELEGATE)).thenReturn(TARGETS);
    }

    @Test
    void pagesVisibleEntriesAcrossDatabaseBatches() {
        AdminLogEntry hidden = entry("another-admin", AdminLogType.CUSTOM_ROLE_ADDED, "{\"field\":\"ROLE_OTHER\"}");
        AdminLogEntry own = entry(DELEGATE, AdminLogType.USER_CREATED, null);
        AdminLogEntry delegatedRole = entry("another-admin", AdminLogType.SYSTEM_ROLE_REMOVED,
                "{\"field\":\"ROLE_ALLOWED\"}");
        AdminLogEntry malformed = entry("another-admin", AdminLogType.CUSTOM_ROLE_ADDED, "invalid");
        when(logDao.myFindByTargets(eq(TARGETS), any(Pageable.class))).thenAnswer(invocation -> {
            Pageable batch = invocation.getArgument(1);
            if (batch.getPageNumber() == 0) {
                List<AdminLogEntry> entries = new ArrayList<>(Collections.nCopies(batch.getPageSize() - 1, hidden));
                entries.add(own);
                return entries;
            }
            return List.of(malformed, delegatedRole);
        });

        assertEquals(List.of(own), service.find(delegate, 0, 1));
        assertEquals(List.of(delegatedRole), service.find(delegate, 1, 1));
    }

    @Test
    void filtersTargetLogsAndDeniesTargetsOutsideDelegation() {
        AdminLogEntry hidden = entry("another-admin", AdminLogType.USER_CREATED, "{\"field\":\"ROLE_ALLOWED\"}");
        AdminLogEntry visible = entry("another-admin", AdminLogType.CUSTOM_ROLE_ADDED, "{\"field\":\"ROLE_ALLOWED\"}");
        when(logDao.findByTarget(eq(TARGET), any(Pageable.class))).thenReturn(List.of(hidden, visible));

        assertEquals(List.of(visible), service.findForTarget(delegate, TARGET, 0, 10));
        assertThrows(AccessDeniedException.class, () -> service.findForTarget(delegate, "outside", 0, 10));
    }

    @Test
    void returnsNoLogsWhenDelegationIsMissing() {
        when(delegationDao.findFirstByUid(DELEGATE)).thenReturn(null);

        assertEquals(List.of(), service.find(delegate, 0, 10));
        assertThrows(AccessDeniedException.class, () -> service.findForTarget(delegate, TARGET, 0, 10));
        verifyNoInteractions(logDao);
    }

    @Test
    void superuserCanStillReadAllLogs() {
        Authentication superuser = new PreAuthenticatedAuthenticationToken("admin", null,
                AuthorityUtils.createAuthorityList("ROLE_SUPERUSER"));
        AdminLogEntry entry = entry("another-admin", AdminLogType.USER_CREATED, null);
        when(logDao.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(entry)));

        assertEquals(List.of(entry), service.find(superuser, 0, 10));
        verifyNoInteractions(delegationDao, advancedDelegationDao);
    }

    private AdminLogEntry entry(String admin, AdminLogType type, String changes) {
        return new AdminLogEntry(admin, TARGET, type, new Date(0), changes);
    }
}
