package com.stack.ecom.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaticCacheTest {

    @Autowired MockMvc mvc;

    @Test
    void filesWithAHashAreKeptForAYear() throws Exception {
        mvc.perform(get("/cachetest-ABCD1234.js")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
    }

    @Test
    void otherFilesAndPrivateDataAreNotKept() throws Exception {
        mvc.perform(get("/cachetest.js")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/api/customer/products"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void aMissingFileIsNotRemembered() throws Exception {
        mvc.perform(get("/missing-ABCD1234.js")).andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }
}
