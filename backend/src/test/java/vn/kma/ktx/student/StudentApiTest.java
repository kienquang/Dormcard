package vn.kma.ktx.student;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.security.SecurityConfig;

@WebMvcTest(StudentController.class)
@Import({SecurityConfig.class, StudentService.class, StudentApiTest.Stores.class})
@TestPropertySource(properties = "ktx.security.jwt-secret=khoa-kiem-thu-du-dai-hon-ba-muoi-hai-byte")
class StudentApiTest {
    private static final String BODY = """
            {"studentCode":"CT070322","fullName":"Hung","dateOfBirth":"2004-10-16","contractEnd":"2027-06-30"}""";

    @TestConfiguration
    static class Stores {
        @Bean
        InMemoryStudents students() {
            return new InMemoryStudents();
        }

        @Bean
        AuditTrail audit() {
            return (actor, action, type, id, description) -> { };
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private InMemoryStudents students;

    @BeforeEach
    void setUp() {
        students.clear();
    }

    private static RequestPostProcessor as(String role) {
        return jwt().jwt(token -> token.subject("admin")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void should_create_then_read_student_as_admin() throws Exception {
        mvc.perform(post("/api/students").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateOfBirth").value("2004-10-16"));
        mvc.perform(get("/api/students/1").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentCode").value("CT070322"));
    }

    @Test
    void should_forbid_student_role_from_reading_records() throws Exception {
        mvc.perform(get("/api/students/1").with(as("STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/students").with(as("STUDENT"))).andExpect(status().isForbidden());
    }

    @Test
    void should_require_login() throws Exception {
        mvc.perform(get("/api/students")).andExpect(status().isUnauthorized());
    }

    @Test
    void should_return_400_for_oversized_page() throws Exception {
        mvc.perform(get("/api/students?size=101").with(as("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));
    }

    @Test
    void should_return_400_for_invalid_student_code() throws Exception {
        mvc.perform(post("/api/students").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("CT070322", "co dau cach")))
                .andExpect(status().isBadRequest());
    }
}
