package org.georchestra.console.ws.security.api;

import java.util.List;
import java.util.Optional;

import org.georchestra.security.api.OrganizationsApi;
import org.georchestra.security.api.UsersApi;
import org.georchestra.security.model.GeorchestraUser;
import org.georchestra.security.model.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SecurityApiControllerTest {

    @Mock
    private UsersApi users;
    @Mock
    private OrganizationsApi orgs;
    @InjectMocks
    private SecurityApiController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void fetchUsersByUsernameIgnoresUnknownAndDuplicateNames() throws Exception {
        GeorchestraUser admin = new GeorchestraUser();
        admin.setUsername("testadmin");
        GeorchestraUser user = new GeorchestraUser();
        user.setUsername("testuser");
        when(users.findByUsername("testadmin")).thenReturn(Optional.of(admin));
        when(users.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(users.findByUsername("missing")).thenReturn(Optional.empty());

        mvc.perform(post("/internal/users/fetch-by-usernames")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        ["testuser", "missing", "testadmin", "testuser"]
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].username").value("testuser"))
                .andExpect(jsonPath("$[1].username").value("testadmin"));
        verify(users).findByUsername("testuser");
    }

    @Test
    void fetchOrganizationsByShortNameOmitsMembers() throws Exception {
        Organization psc = new Organization();
        psc.setShortName("PSC");
        psc.setMembers(List.of("testadmin"));
        Organization c2c = new Organization();
        c2c.setShortName("C2C");
        when(orgs.findByShortName("PSC")).thenReturn(Optional.of(psc));
        when(orgs.findByShortName("C2C")).thenReturn(Optional.of(c2c));
        when(orgs.findByShortName("missing")).thenReturn(Optional.empty());

        mvc.perform(post("/internal/organizations/fetch-by-shortnames")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        ["PSC", "missing", "C2C", "PSC"]
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].shortName").value("PSC"))
                .andExpect(jsonPath("$[0].members").isEmpty())
                .andExpect(jsonPath("$[1].shortName").value("C2C"));
        verify(orgs).findByShortName("PSC");
        assertEquals(List.of("testadmin"), psc.getMembers());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/internal/users/fetch-by-usernames", "/internal/organizations/fetch-by-shortnames"})
    void emptyBatchReturnsAnEmptyJsonArray(String path) throws Exception {
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
