package com.sakan.common.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.sakan.support.AbstractIntegrationTest;
import com.sakan.support.tags.RegressionTest;

@RegressionTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class HealthEndpointIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void healthEndpointReportsDatabaseAndRespondsWithRequestId(CapturedOutput output) throws Exception {
        mvc.perform(get("/actuator/health").header(RequestIdFilter.HEADER_NAME, "health-check-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(header().string(RequestIdFilter.HEADER_NAME, "health-check-123"));

        assertThat(output.getAll()).contains("\"requestId\":\"health-check-123\"");
    }
}
