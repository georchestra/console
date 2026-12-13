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

package org.georchestra.console.ws.backoffice.users;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.io.IOUtils;
import org.georchestra.console.dao.AdvancedDelegationDao;
import org.georchestra.ds.DataServiceException;
import org.json.JSONArray;
import org.json.JSONException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.ldap.NameNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.context.request.NativeWebRequest;

import lombok.NonNull;

@Controller
@Tag(name = "Account API", description = "Endpoints related to the current authenticated account.")
public class UsersExport {

    private static final String USERS_EXPORT = "/private/export/users";
    private static final String CSV = "text/csv; charset=utf-8";
    private static final String VCARD = "text/vcard; charset=utf-8";
    private static final MediaType CSV_TYPE = MediaType.parseMediaType(CSV);
    private static final MediaType VCARD_TYPE = MediaType.parseMediaType(VCARD);
    private static final HeaderContentNegotiationStrategy ACCEPT_HEADER = new HeaderContentNegotiationStrategy();

    private @Autowired GDPRAccountWorker gdprInfoExporter;

    private UserInfoExporter accountInfoExporter;

    @Autowired
    private AdvancedDelegationDao advancedDelegationDao;

    public @Autowired UsersExport(UserInfoExporter accountInfoExporter) {
        this.accountInfoExporter = accountInfoExporter;
    }

    /**
     * Generates a ZIP file bundle with all the calling user's EU
     * <a href="https://eugdpr.org/">General Data Protection Regulation</a>)
     * relevant information available on the system.
     */
    @Operation(
            summary = "Download current user GDPR data",
            description = "Generates a ZIP archive containing the GDPR-relevant data available for the current authenticated user.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "ZIP archive generated"),
                    @ApiResponse(responseCode = "403", description = "Unauthorized access"),
                    @ApiResponse(responseCode = "500", description = "Export generation failed")
            })
    @GetMapping(value = "/account/gdpr/download", produces = "application/zip")
    public void downloadUserData(HttpServletResponse response)
            throws NameNotFoundException, DataServiceException, IOException {

        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        final String userId = auth.getName();

        Resource data = gdprInfoExporter.generateUserData(userId);

        int contentLength;
        try {
            File file = data.getFile();
            contentLength = (int) file.length();
        } catch (IOException notAFileResource) {
            contentLength = 0;
        }
        try {
            String fileName = userId + "_account_data.zip";
            response.setContentType("application/zip");
            response.setContentLength(contentLength);
            response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

            IOUtils.copy(data.getInputStream(), response.getOutputStream());
            response.flushBuffer();
        } finally {
            gdprInfoExporter.dispose(data);
        }
    }

    @Operation(
            summary = "Export users as CSV",
            description = "Use POST /private/export/users with Accept: text/csv.",
            deprecated = true,
            tags = { "Private API" },
            responses = @ApiResponse(responseCode = "200", description = "CSV export"))
    @PostMapping(value = USERS_EXPORT + ".csv", consumes = MediaType.APPLICATION_JSON_VALUE, produces = CSV)
    @ResponseBody
    public String getUsersAsCsv(@RequestBody String users) throws Exception {
        return exportUsersAsCsv(users);
    }

    @Operation(
            summary = "Export users as vCard",
            description = "Use POST /private/export/users with Accept: text/vcard.",
            deprecated = true,
            tags = { "Private API" },
            responses = @ApiResponse(responseCode = "200", description = "vCard export"))
    @PostMapping(value = USERS_EXPORT + ".vcf", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = "text/x-vcard; charset=utf-8")
    @ResponseBody
    public String getUsersAsVcard(@RequestBody String users) throws Exception {
        return exportUsersAsVcard(users);
    }

    @Operation(summary = "Export users", description = "Returns CSV by default or vCard with Accept: text/vcard.",
            tags = { "Private API" },
            responses = {
                    @ApiResponse(responseCode = "200", description = "Requested user export"),
                    @ApiResponse(responseCode = "406", description = "Requested export format is unavailable")
            })
    @PostMapping(value = USERS_EXPORT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = { CSV, VCARD })
    public ResponseEntity<String> exportUsers(@RequestBody String users, NativeWebRequest request) throws Exception {
        List<MediaType> accepted = ACCEPT_HEADER.resolveMediaTypes(request);
        double csvQuality = qualityFor(CSV_TYPE, accepted);
        double vcardQuality = qualityFor(VCARD_TYPE, accepted);
        if (csvQuality == 0 && vcardQuality == 0) {
            throw new HttpMediaTypeNotAcceptableException(List.of(CSV_TYPE, VCARD_TYPE));
        }

        boolean exportVcard = vcardQuality > csvQuality;
        return ResponseEntity.ok()
                .contentType(exportVcard ? VCARD_TYPE : CSV_TYPE)
                .varyBy(HttpHeaders.ACCEPT)
                .body(exportVcard ? exportUsersAsVcard(users) : exportUsersAsCsv(users));
    }

    private double qualityFor(MediaType format, List<MediaType> accepted) {
        MediaType bestMatch = null;
        for (MediaType candidate : accepted) {
            if (candidate.includes(format)
                    && (candidate.getCharset() == null || candidate.getCharset().equals(format.getCharset()))
                    && (bestMatch == null || candidate.removeQualityValue()
                            .isMoreSpecific(bestMatch.removeQualityValue()))) {
                bestMatch = candidate;
            }
        }
        // A specific exclusion takes precedence over an otherwise acceptable wildcard.
        return bestMatch == null ? 0 : bestMatch.getQualityValue();
    }

    private String exportUsersAsCsv(String users) throws Exception {
        String[] parsedUsers = parseUserNamesFromJSONArray(users);
        checkAccessPermissionToUsersData(parsedUsers);
        @NonNull
        String csvUsers = accountInfoExporter.exportUsersAsCsv(parsedUsers);
        return csvUsers;
    }

    private String exportUsersAsVcard(String users) throws Exception {
        String[] parsedUsers = parseUserNamesFromJSONArray(users);
        checkAccessPermissionToUsersData(parsedUsers);
        @NonNull
        String vcards = accountInfoExporter.exportUsersAsVcard(parsedUsers);
        return vcards;
    }

    /**
     * Parses and returns the user names given as a JSON array (e.g.
     * {@code ["admin", "testuser"]})
     */
    private String[] parseUserNamesFromJSONArray(String rawUsers) {
        JSONArray jsonUsers = new JSONArray(rawUsers);
        String[] users = StreamSupport.stream(jsonUsers.spliterator(), false).toArray(String[]::new);
        return users;
    }

    /**
     * Checks that the calling user has permissions to view data regarding the
     * requested users
     *
     * @throws AccessDeniedException if current user does not have permissions to
     *                               view data of all requested users
     */
    private void checkAccessPermissionToUsersData(String[] users) throws JSONException {
        // check if user is under delegation for delegated admins
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!auth.getAuthorities().contains(AdvancedDelegationDao.ROLE_SUPERUSER)) {
            Set<String> usersUnderDelegation = this.advancedDelegationDao.findUsersUnderDelegation(auth.getName());
            List<String> invalid = Arrays.stream(users).filter(u -> !usersUnderDelegation.contains(u))
                    .collect(Collectors.toList());
            if (!invalid.isEmpty()) {
                throw new AccessDeniedException("Some users are not under delegation: " + invalid);
            }
        }
    }

}
