package vn.kma.ktx.dormitory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.kma.ktx.security.SecurityConfig;

@WebMvcTest(DormitoryController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = "ktx.security.jwt-secret=khoa-kiem-thu-du-dai-hon-ba-muoi-hai-byte")
class DormitoryApiTest {
    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private DormitoryService dormitory;

    private static RequestPostProcessor as(String role) {
        return jwt().jwt(token -> token.subject("admin")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void should_create_building_as_admin() throws Exception {
        when(dormitory.createBuilding(any(), any())).thenReturn(new Building(1, "A1", "Toa A1"));

        mvc.perform(post("/api/buildings").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"A1\",\"name\":\"Toa A1\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void should_forbid_non_admin() throws Exception {
        mvc.perform(get("/api/buildings").with(as("STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/buildings").with(as("CASHIER"))).andExpect(status().isForbidden());
    }

    @Test
    void should_reject_capacity_over_20() throws Exception {
        mvc.perform(post("/api/rooms").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":1,\"code\":\"101\",\"capacity\":21}"))
                .andExpect(status().isBadRequest());
    }
}
