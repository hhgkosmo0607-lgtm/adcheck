package app.briefly.catalog.adapter.in.web;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.shared.domain.ProductSpecs.SpecLine;
import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/** 후보 조회로 저장되지 않고 본인 제품만 읽는지 확인한다. 외부 페이지는 가짜다. */
@IntegrationTest
class SpecSuggestionsApiTest extends ApiTest {
    @MockitoBean SalesPageReader pages;
    @Test void suggestionsArePrivateAndNeedExplicitSave() throws Exception {
        var owner = newUser(); var other = newUser();
        String id = createProduct(owner, "상세 정보 시험");
        putAs(owner, "/api/products/{id}", Map.of("name", "셔츠", "salesUrl", "https://fixture.invalid/product"), id).andExpect(status().isOk());
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("소재: 면 100%", null,
                List.of(new SpecLine("소재", "면 100%"))));
        var response = postAs(owner, "/api/products/{id}/spec-suggestions", Map.of(), id).andExpect(status().isOk());
        assertThat(json(response).path("source").asString()).isEqualTo("table");
        assertThat(json(response).path("lines").path(0).path("value").asString()).isEqualTo("면 100%");
        assertThat(json(response).path("lines").path(0).path("recommended").asBoolean()).isTrue();
        assertThat(json(getAs(owner, "/api/products/{id}", id)).path("product").path("specs").path("lines").size()).isZero();
        postAs(other, "/api/products/{id}/spec-suggestions", Map.of(), id).andExpect(status().isNotFound());
        postAs(null, "/api/products/{id}/spec-suggestions", Map.of(), id).andExpect(status().isUnauthorized());
        verify(pages, times(1)).read(any());
    }
}
