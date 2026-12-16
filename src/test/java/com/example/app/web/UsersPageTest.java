package com.example.app.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class UsersPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void indexPageLinksToUsersPage() throws Exception {
        assertThat(body("/index.html", "text/html")).contains("href=\"/users.html\"");
    }

    @Test
    void usersPageHasTitleFormAndHomeLink() throws Exception {
        String html = body("/users.html", "text/html");
        assertThat(html).contains("<title>사용자 관리</title>");
        assertThat(html).contains("href=\"/\"");
        assertThat(html).contains("id=\"add-form\"", "id=\"new-name\"", "id=\"new-email\"", "id=\"new-phone\"",
                "id=\"new-grade\"", "id=\"new-job-title\"");
        assertThat(html).contains("<script src=\"users.js\"></script>");
    }

    @Test
    void usersPageHasDepartmentFilter() throws Exception {
        assertThat(body("/users.html", "text/html")).contains("id=\"department-filter\"", "id=\"filtered-empty\"");
        assertThat(body("/users.js", "text/javascript")).contains("matchesFilter", "'none'");
    }

    @Test
    void usersScriptIsServed() throws Exception {
        assertThat(body("/users.js", "text/javascript")).contains("'/users'", "'/users/grades'");
    }

    private String body(String path, String contentType) throws Exception {
        return mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(contentType))
                .andReturn()
                .getResponse()
                // Static resources are served without a charset parameter, so decode as UTF-8 explicitly.
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
