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

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.georchestra.console.model.AdminLogEntry;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@Tag(name = "Private API", description = "Private JSON endpoints used by backoffice features or legacy clients.")
public class LogController {

    private static final String REQUEST_MAPPING = "/private/admin_logs";

    private final AdminLogService logService;

    public LogController(AdminLogService logService) {
        this.logService = logService;
    }

    /**
     * Returns array of logs using json syntax.
     *
     * <pre>
     *     {"logs": [
     *		{
     *			"admin": "testadmin",
     *			"date": "2016-03-22T15:26:21.087+0100",
     *			"target": "testeditor",
     *			"type": "Email sent"
     *		},
     *		{
     *			"admin": "testadmin",
     *			"date": "2016-03-21T17:50:09.258+0100",
     *			"target": "joe",
     *			"type": "Email sent"
     *		},
     *		{
     *			"admin": "testadmin",
     *			"date": "2016-03-21T17:50:09.258+0100",
     *			"target": "marie",
     *			"type": "Email sent"
     *		}
     *	]}
     * </pre>
     *
     */
    @Operation(
            summary = "List logs for one target",
            description = "Returns administration logs for one target user.\n\n"
                    + "Legacy note: the current Thymeleaf log screen uses a dedicated server-side controller instead of this endpoint. "
                    + "Verify external consumers before changing or removing it.",
            responses = @ApiResponse(responseCode = "200", description = "Log entries"))
    @GetMapping(value = REQUEST_MAPPING + "/{target}/{limit}/{page}", produces = "application/json; charset=utf-8")
    @ResponseBody
    public List<AdminLogEntry> find(@PathVariable String target, @PathVariable int limit, @PathVariable int page,
            Authentication auth) {
        return logService.findForTarget(auth, target, page, limit);
    }

    @Operation(
            summary = "List logs",
            description = "Returns paginated administration logs.\n\n"
                    + "Legacy note: the current Thymeleaf log screen uses a dedicated server-side controller instead of this endpoint. "
                    + "Verify external consumers before changing or removing it.",
            responses = @ApiResponse(responseCode = "200", description = "Log entries"))
    @GetMapping(value = REQUEST_MAPPING + "/{limit}/{page}", produces = "application/json; charset=utf-8")
    @ResponseBody
    public List<AdminLogEntry> find(@PathVariable int limit, @PathVariable int page, Authentication auth) {
        return logService.find(auth, page, limit);
    }
}
