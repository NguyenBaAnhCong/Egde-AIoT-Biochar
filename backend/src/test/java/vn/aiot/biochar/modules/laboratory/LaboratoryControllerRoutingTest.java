package vn.aiot.biochar.modules.laboratory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.aiot.biochar.dto.BulkActionResult;

/**
 * Guards the route table: {@code /results/bulk/{action}} must not be captured by the
 * single-result routes {@code /results/{id}/verify|approve|reject}.
 */
class LaboratoryControllerRoutingTest {

    private static final String RESULT_ID = "11111111-2222-3333-4444-555555555555";

    private LaboratoryService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(LaboratoryService.class);
        mvc = MockMvcBuilders.standaloneSetup(new LaboratoryController(service))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @Test
    void bulkActionsAreNotCapturedBySingleResultRoutes() throws Exception {
        when(service.bulkAction(any(), eq("verify"), any(), any())).thenReturn(new BulkActionResult("verify", 1));
        when(service.bulkAction(any(), eq("approve"), any(), any())).thenReturn(new BulkActionResult("approve", 1));

        mvc.perform(post("/api/v1/laboratory/results/bulk/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + RESULT_ID + "\"]}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/laboratory/results/bulk/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + RESULT_ID + "\"]}"))
                .andExpect(status().isOk());

        verify(service).bulkAction(any(), eq("verify"), eq(List.of(RESULT_ID)), any());
        verify(service).bulkAction(any(), eq("approve"), eq(List.of(RESULT_ID)), any());
        verify(service, never()).applyResultAction(any(), any(), any(), any());
    }

    @Test
    void singleResultActionsStillRouteByUuid() throws Exception {
        when(service.applyResultAction(any(), eq(RESULT_ID), eq("verify"), any())).thenReturn(Map.of());

        mvc.perform(post("/api/v1/laboratory/results/" + RESULT_ID + "/verify"))
                .andExpect(status().isOk());

        verify(service).applyResultAction(any(), eq(RESULT_ID), eq("verify"), any());
    }
}
