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

/** The shared header, the "현재 사용자" picker and the department page are served and wired up. */
@SpringBootTest
@AutoConfigureMockMvc
class CommonLayoutTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void everyPageHasTheHeaderAndLoadsCommonScript() throws Exception {
        for (String page : new String[] {"/index.html", "/users.html", "/todo.html", "/departments.html", "/projects.html",
                "/customers.html", "/attendance.html", "/attendance-board.html", "/dashboard.html"}) {
            String html = body(page, "text/html");
            assertThat(html).as(page).contains("<header class=\"app-header\"", "<script src=\"common.js\"></script>",
                    "<link rel=\"icon\" href=\"/favicon.svg\"");
        }
    }

    @Test
    void faviconIsServed() throws Exception {
        assertThat(body("/favicon.svg", "image/svg+xml")).contains("<svg");
    }

    @Test
    void commonScriptDrawsMenuAndUserPicker() throws Exception {
        String js = body("/common.js", "text/javascript");
        assertThat(js).contains("'/users.html'", "'/departments.html'", "'/projects.html'", "'/attendance.html'", "'/attendance-board.html'", "'/todo.html'", "'/customers.html'", "'/dashboard.html'", "'current-user'",
                "'/departments'", "app:user-changed");
    }

    @Test
    void departmentsPageUsesAlpineComponent() throws Exception {
        String html = body("/departments.html", "text/html");
        assertThat(html).contains("<title>부서 관리</title>", "href=\"/\"", "x-data=\"departmentsPage()\"",
                "<script src=\"departments.js\"></script>",
                "<script defer src=\"vendor/alpine-3.17.6.min.js\"></script>");
        assertThat(body("/departments.js", "text/javascript")).contains("function departmentsPage()", "'/departments'");
        assertThat(body("/vendor/alpine-3.17.6.min.js", "text/javascript")).contains("Alpine");
    }

    @Test
    void dashboardPageUsesAlpineComponentAndDashboardApi() throws Exception {
        String html = body("/dashboard.html", "text/html");
        assertThat(html).contains("<title>투입 현황</title>", "x-data=\"dashboardPage()\"", "id=\"allocation-table\"",
                "id=\"ending-table\"", "id=\"available-table\"", "id=\"project-table\"",
                "<script src=\"dashboard.js\"></script>");
        assertThat(body("/dashboard.js", "text/javascript")).contains("function dashboardPage()",
                "'/dashboard/summary?'", "'/dashboard/allocations?'", "'/dashboard/ending-assignments?'",
                "'/dashboard/availability?'", "'/dashboard/projects?'");
        // 내 투입 일정 lives on 내 홈 (moved from 내 근태).
        assertThat(body("/index.html", "text/html")).contains("id=\"my-schedule\"");
        assertThat(body("/home.js", "text/javascript")).contains("'/dashboard/my-schedule?userId='");
        assertThat(body("/attendance.html", "text/html")).doesNotContain("id=\"my-schedule\"");
        assertThat(body("/index.html", "text/html")).contains("href=\"/dashboard.html\"");
    }

    @Test
    void indexIsMyHomeAndKeepsTheFullMenu() throws Exception {
        assertThat(body("/index.html", "text/html")).contains("x-data=\"homePage()\"", "id=\"home-approvals\"",
                "id=\"home-projects\"", "전체 메뉴", "vendor/alpine-3.17.6.min.js", "attendance-common.js");
        assertThat(body("/home.js", "text/javascript")).contains("function homePage()", "'/home?viewerId='",
                "'/attendance/corrections/'");
        // 내 홈 links to a day's correction form on 내 근태.
        assertThat(body("/attendance.js", "text/javascript")).contains("openAsked(");
    }

    @Test
    void usersPageHasDepartmentAndAdminFields() throws Exception {
        String html = body("/users.html", "text/html");
        assertThat(html).contains("id=\"new-department\"", "id=\"new-admin\"", "id=\"read-only\"");
        assertThat(body("/users.js", "text/javascript")).contains("departmentId", "App.canManage()");
    }

    @Test
    void indexLinksToDepartmentsAndProjectsPages() throws Exception {
        assertThat(body("/index.html", "text/html")).contains("href=\"/departments.html\"", "href=\"/projects.html\"");
    }

    @Test
    void projectsPageUsesAlpineComponent() throws Exception {
        String html = body("/projects.html", "text/html");
        assertThat(html).contains("<title>프로젝트 관리</title>", "x-data=\"projectsPage()\"",
                "<script src=\"projects.js\"></script>");
        assertThat(body("/projects.js", "text/javascript")).contains("function projectsPage()", "'/projects'",
                "'/assignments'", "'/contracts'", "'/customers'");
    }

    @Test
    void customersPageUsesAlpineComponent() throws Exception {
        String html = body("/customers.html", "text/html");
        assertThat(html).contains("<title>고객사 관리</title>", "x-data=\"customersPage()\"",
                "<script src=\"customers.js\"></script>");
        assertThat(body("/customers.js", "text/javascript")).contains("function customersPage()", "'/customers'",
                "expiringWithinDays");
        assertThat(body("/index.html", "text/html")).contains("href=\"/customers.html\"");
    }

    @Test
    void attendancePagesUseAlpineComponents() throws Exception {
        assertThat(body("/attendance.html", "text/html")).contains("<title>내 근태</title>",
                "x-data=\"attendancePage()\"", "<script src=\"attendance-common.js\"></script>", "id=\"punch-button\"");
        assertThat(body("/attendance-board.html", "text/html")).contains("<title>근태 현황</title>",
                "x-data=\"boardPage()\"", "<script src=\"attendance-board.js\"></script>");
        assertThat(body("/attendance.js", "text/javascript")).contains("'/attendance/today?userId='",
                "'/attendance/corrections'");
        assertThat(body("/attendance-board.js", "text/javascript")).contains("'/attendance/board?month='",
                "'/attendance/vacation'", "'/holidays'");
        assertThat(body("/index.html", "text/html")).contains("href=\"/attendance.html\"",
                "href=\"/attendance-board.html\"");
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
