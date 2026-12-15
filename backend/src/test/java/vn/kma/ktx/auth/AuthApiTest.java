package vn.kma.ktx.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import vn.kma.ktx.security.SecurityConfig;

/** Kiem tra tang web va bao mat that (JWT, vai tro, ep doi mat khau) voi kho du lieu gia. */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthService.class, TokenService.class, LoginThrottle.class, AuthApiTest.Stores.class})
@TestPropertySource(properties = "ktx.security.jwt-secret=khoa-kiem-thu-du-dai-hon-ba-muoi-hai-byte")
class AuthApiTest {
    private static final String PASSWORD = "mat-khau-tam-1";

    @TestConfiguration
    static class Stores {
        @Bean
        InMemoryAuthStores.Users users() {
            return new InMemoryAuthStores.Users();
        }

        @Bean
        InMemoryAuthStores.RefreshTokens refreshTokens() {
            return new InMemoryAuthStores.RefreshTokens();
        }

        @Bean
        InMemoryAuthStores.Audit audit() {
            return new InMemoryAuthStores.Audit();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private InMemoryAuthStores.Users users;
    @Autowired
    private InMemoryAuthStores.RefreshTokens refreshTokens;
    @Autowired
    private PasswordEncoder passwords;
    @Autowired
    private LoginThrottle throttle;

    @BeforeEach
    void setUp() {
        users.clear();
        refreshTokens.clear();
        throttle.recordSuccess("cashier");
        throttle.recordSuccess("newbie");
        users.insert("cashier", passwords.encode(PASSWORD), Role.CASHIER, null, false);
        users.insert("newbie", passwords.encode(PASSWORD), Role.ADMIN, null, true);
    }

    @Test
    void should_return_tokens_and_user_on_login() throws Exception {
        login("cashier", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("CASHIER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void should_return_401_with_code_on_wrong_password() throws Exception {
        login("cashier", "sai-mat-khau")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void should_return_400_when_body_is_empty() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));
    }

    @Test
    void should_return_401_without_token() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void should_return_current_user_with_token() throws Exception {
        String token = accessToken("cashier");

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("cashier"));
    }

    @Test
    void should_reject_a_tampered_token() throws Exception {
        String token = accessToken("cashier");

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void should_let_a_normal_token_past_authorization() throws Exception {
        String token = accessToken("cashier");

        // Chua co API sinh vien: 404 nghia la da qua tang phan quyen.
        mvc.perform(get("/api/students").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void should_block_other_apis_until_temporary_password_is_changed() throws Exception {
        String token = accessToken("newbie");

        mvc.perform(get("/api/students").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void should_allow_changing_the_temporary_password() throws Exception {
        String token = accessToken("newbie");

        mvc.perform(post("/api/auth/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"" + PASSWORD + "\",\"newPassword\":\"mat-khau-moi-22\"}"))
                .andExpect(status().isNoContent());

        login("newbie", "mat-khau-moi-22").andExpect(jsonPath("$.user.mustChangePassword").value(false));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private String accessToken(String username) throws Exception {
        String body = login(username, PASSWORD).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asText();
    }
}
