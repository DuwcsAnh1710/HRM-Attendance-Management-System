package com.example.hrms.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Thin helper: JSON login + authed requests through MockMvc with spring
 * security.
 */
public class TestClient {

    private final MockMvc mvc;
    private final ObjectMapper om = new ObjectMapper();

    public TestClient(WebApplicationContext context) {
        this.mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    public MockMvc mvc() {
        return mvc;
    }

    /** login and return the bearer token */
    public String login(String email, String password) throws Exception {
        Map<String, String> body = new HashMap<>();
        body.put("username", email);
        body.put("password", password);
        MvcResult result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/auth/log-in")
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(body)))
                .andReturn();
        if (result.getResponse().getStatus() != 200)
            return null;
        JsonNode node = om.readTree(result.getResponse().getContentAsString());
        return node.path("result").path("token").asText(null);
    }

    public MvcResult get(String url, String token) throws Exception {
        var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url);
        if (token != null)
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(builder).andReturn();
    }

    public MvcResult post(String url, String token, Object body) throws Exception {
        var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post(url).contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(body));
        if (token != null)
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(builder).andReturn();
    }

    public MvcResult put(String url, String token, Object body) throws Exception {
        var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put(url).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        if (token != null)
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(builder).andReturn();
    }

    public MvcResult delete(String url, String token) throws Exception {
        var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url);
        if (token != null)
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(builder).andReturn();
    }

    public MvcResult patch(String url, String token) throws Exception {
        var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(url);
        if (token != null)
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(builder).andReturn();
    }
}
