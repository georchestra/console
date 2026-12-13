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

import java.util.Date;
import java.util.Set;

import org.georchestra.console.model.AdminLogEntry;
import org.georchestra.console.model.AdminLogType;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class AdminLogActionViewTest {

    private final SpringTemplateEngine engine = new SpringTemplateEngine();

    AdminLogActionViewTest() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        engine.setTemplateResolver(resolver);
    }

    @Test
    void displaysRoleNameAsTextForAssignmentsAndRemovals() {
        assertEquals("A custom role was added (GN_EDITOR)",
                renderAction(AdminLogType.CUSTOM_ROLE_ADDED, "{\"field\":\"GN_EDITOR\"}"));
        assertEquals("System role was removed (<b>role</b>)",
                renderAction(AdminLogType.SYSTEM_ROLE_REMOVED, "{\"field\":\"<b>role</b>\"}"));
    }

    @Test
    void showsTheGenericLabelForMissingOrUnrelatedDetails() {
        assertEquals("A custom role was added", renderAction(AdminLogType.CUSTOM_ROLE_ADDED, "invalid"));
        assertEquals("A custom role was added", renderAction(AdminLogType.CUSTOM_ROLE_ADDED, "{}"));
        assertEquals("A user was created",
                renderAction(AdminLogType.USER_CREATED, "{\"field\":\"GN_EDITOR\"}"));
    }

    private String renderAction(AdminLogType type, String details) {
        Context context = new Context();
        context.setVariable("log", new AdminLogEntry("admin", "user", type, new Date(0), details));
        return Jsoup.parse(engine.process("fragments/layout", Set.of("logAction"), context)).text();
    }
}
