package cn.materials.portal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
  "spring.datasource.url=jdbc:h2:mem:auth-redirect;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
  "app.origin=http://localhost:5173",
  "app.bootstrap-user=operator",
  "app.bootstrap-password=Test-Operator-2026!",
  "app.demo=false",
  "app.center.enabled=false",
  "app.local-public-auth-enabled=false",
})
@AutoConfigureMockMvc
class PublicAuthRedirectIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired Store store;
  @Autowired Auth auth;

  @Test
  void sendsRegistrationToMainPlatformAndRejectsLocalRegistration() throws Exception {
    mvc.perform(get("/api/public/auth-config"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.localPublicAuthEnabled").value(false));
    mvc.perform(get("/api/public/main-platform-login"))
      .andExpect(redirectedUrl("https://biomedtech.matbd.cn/auth/login"));
    mvc.perform(get("/auth/center/login"))
      .andExpect(redirectedUrlPattern("http://localhost:5173/login?error=*"));
    mvc.perform(submit("/api/auth/register", Map.of(
      "username", "new_member", "name", "New member", "password", "Test-Member-2026!"
    ))).andExpect(status().isForbidden()).andExpect(cookie().doesNotExist("PORTAL_SESSION"));
  }

  @Test
  void onlyOperatorsCanOpenNewLocalSessions() throws Exception {
    String password = "Test-Member-2026!";
    store.update("INSERT INTO users VALUES(?,?,?,?,?,?,?)", Store.id(), "existing_member",
      "Existing member", auth.passwords.encode(password), "MEMBER", true, Store.now());
    mvc.perform(submit("/api/auth/login", Map.of("username", "existing_member", "password", password)))
      .andExpect(status().isForbidden()).andExpect(cookie().doesNotExist("PORTAL_SESSION"));
    Cookie session = mvc.perform(submit("/api/auth/login", Map.of(
      "username", "operator", "password", "Test-Operator-2026!"
    )))
      .andExpect(status().isOk())
      .andReturn().getResponse().getCookie("PORTAL_SESSION");
    mvc.perform(get("/api/operator/categories").cookie(session)).andExpect(status().isOk());
  }

  private MockHttpServletRequestBuilder submit(String path, Map<String, String> data) {
    return post(path).header("Origin", "http://localhost:5173")
      .contentType("application/json").content(store.encode(data));
  }
}
