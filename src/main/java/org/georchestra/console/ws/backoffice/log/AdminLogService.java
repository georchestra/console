/*
 * Copyright (C) 2009-2026 by the geOrchestra PSC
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.georchestra.console.dao.AdminLogDao;
import org.georchestra.console.dao.AdvancedDelegationDao;
import org.georchestra.console.dao.DelegationDao;
import org.georchestra.console.model.AdminLogEntry;
import org.georchestra.console.model.DelegationEntry;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

@Service
public class AdminLogService {

    private static final GrantedAuthority ROLE_SUPERUSER = new SimpleGrantedAuthority("ROLE_SUPERUSER");
    private static final Sort RECENT_FIRST = Sort.by(Sort.Direction.DESC, "date", "id");
    private static final int BATCH_SIZE = 200;

    private final AdminLogDao logDao;
    private final AdvancedDelegationDao advancedDelegationDao;
    private final DelegationDao delegationDao;

    public AdminLogService(AdminLogDao logDao, AdvancedDelegationDao advancedDelegationDao, DelegationDao delegationDao) {
        this.logDao = logDao;
        this.advancedDelegationDao = advancedDelegationDao;
        this.delegationDao = delegationDao;
    }

    public List<AdminLogEntry> find(Authentication auth, int page, int limit) {
        return find(auth, null, PageRequest.of(page, limit, RECENT_FIRST));
    }

    public List<AdminLogEntry> findForTarget(Authentication auth, String target, int page, int limit) {
        return find(auth, target, PageRequest.of(page, limit, RECENT_FIRST));
    }

    private List<AdminLogEntry> find(Authentication auth, String target, PageRequest page) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("No authentication");
        }
        if (auth.getAuthorities().contains(ROLE_SUPERUSER)) {
            return target == null ? logDao.findAll(page).getContent() : logDao.findByTarget(target, page);
        }

        String username = auth.getName();
        DelegationEntry delegation = delegationDao.findFirstByUid(username);
        Set<String> targets = delegation == null || delegation.getOrgs() == null ? Set.of()
                : advancedDelegationDao.findUsersUnderDelegation(username);
        if (target != null && !targets.contains(target)) {
            throw new AccessDeniedException("User not under delegation");
        }
        if (targets.isEmpty()) {
            return List.of();
        }

        Set<String> delegatedRoles = delegation.getRoles() == null ? Set.of()
                : new HashSet<>(Arrays.asList(delegation.getRoles()));
        return findVisiblePage(target, targets, username, delegatedRoles, page);
    }

    private List<AdminLogEntry> findVisiblePage(String target, Set<String> targets, String username,
            Set<String> delegatedRoles, PageRequest page) {
        List<AdminLogEntry> visible = new ArrayList<>();
        long remainingOffset = page.getOffset();
        // Page over visible entries while fetching database rows in bounded batches.
        PageRequest batch = PageRequest.of(0, BATCH_SIZE, RECENT_FIRST);
        while (true) {
            List<AdminLogEntry> entries = target == null ? logDao.myFindByTargets(targets, batch)
                    : logDao.findByTarget(target, batch);
            for (AdminLogEntry entry : entries) {
                if (!isVisibleToDelegate(entry, username, delegatedRoles)) {
                    continue;
                }
                if (remainingOffset > 0) {
                    remainingOffset--;
                    continue;
                }
                visible.add(entry);
                if (visible.size() == page.getPageSize()) {
                    return visible;
                }
            }
            if (entries.size() < batch.getPageSize()) {
                return visible;
            }
            batch = batch.next();
        }
    }

    private boolean isVisibleToDelegate(AdminLogEntry entry, String username, Set<String> delegatedRoles) {
        if (username.equals(entry.getAdmin())) {
            return true;
        }
        String role = entry.getRoleName();
        return role != null && delegatedRoles.contains(role);
    }
}
