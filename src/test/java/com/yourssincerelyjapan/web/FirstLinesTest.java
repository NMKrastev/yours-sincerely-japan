package com.yourssincerelyjapan.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The first lines on the home page: the picked one waits in the editor. */
@SpringBootTest
@AutoConfigureMockMvc
class FirstLinesTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @WithMockUser(username = "first-lines@test.bg", roles = "USER")
    void theEditorShowsTheLineThatWasPicked() throws Exception {
        final Matcher lines = Pattern.compile("<a href=\"(/articles/new\\?line=[a-z]+)\">([^<]+)</a>").matcher(page("/"));
        int found = 0;
        while (lines.find()) {
            assertThat(page(lines.group(1))).as(lines.group(1)).contains("placeholder=\"" + lines.group(2).replace("'", "&#39;") + "\u2026\"");
            found++;
        }
        assertThat(found).isEqualTo(3);
    }

    @Test
    @WithMockUser(username = "first-lines@test.bg", roles = "USER")
    void anythingElseInTheAddressChangesNothing() throws Exception {
        for (final String address : new String[]{"/articles/new", "/articles/new?line=", "/articles/new?line=Buy+this"}) {
            assertThat(page(address)).contains("placeholder=\"Where were you, and what happened?\"").doesNotContain("Buy this");
        }
    }

    @Test
    void visitorsAreLedToTheSignUpPage() throws Exception {
        assertThat(page("/")).contains("<a href=\"/users/registration\">A place that surprised you</a>").doesNotContain("line=");
    }

    private String page(String address) throws Exception {
        return this.mockMvc.perform(get(address)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
