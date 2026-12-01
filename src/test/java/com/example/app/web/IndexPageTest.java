package com.example.app.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class IndexPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rootServesWelcomePage() throws Exception {
        // Spring Boot maps "/" to static/index.html with a forward; MockMvc doesn't follow forwards.
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
    }

    @Test
    void indexPageIsMainScreenLinkingToTodo() throws Exception {
        String html = html("/index.html");
        assertThat(html).contains("<title>메인</title>");
        assertThat(html).contains("href=\"/todo.html\"");
    }

    @Test
    void todoPageContainsTitleAndHomeLink() throws Exception {
        String html = html("/todo.html");
        assertThat(html).contains("<title>할 일 목록</title>");
        assertThat(html).contains("href=\"/\"");
    }

    private String html(String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andReturn();
        // Static resources are served without a charset parameter, so decode as UTF-8 explicitly.
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
