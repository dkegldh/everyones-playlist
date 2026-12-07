package com.jin.everyonesplaylist.global.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

class CursorResponseTest {

  record Item(UUID id, Instant createdAt) {
  }

  private static List<Item> items(int count) {
    return java.util.stream.IntStream.range(0, count)
        .mapToObj(i -> new Item(UUID.randomUUID(), Instant.parse("2026-01-01T00:00:00Z").plusSeconds(i)))
        .toList();
  }

  @Test
  @DisplayName("limit보다 1건 더 조회되면 hasNext=true, 마지막 항목으로 다음 커서를 만든다")
  void hasNext() {
    List<Item> fetched = items(4);
    CursorResponse<Item> r = CursorResponse.of(fetched, 3, i -> i.createdAt().toString(), Item::id, 10, "createdAt", SortDirection.DESCENDING);
    assertThat(r.data()).hasSize(3);
    assertThat(r.hasNext()).isTrue();
    assertThat(r.nextCursor()).isEqualTo(fetched.get(2).createdAt().toString());
    assertThat(r.nextIdAfter()).isEqualTo(fetched.get(2).id());
  }

  @Test
  @DisplayName("limit 이하로 조회되면 hasNext=false, 다음 커서는 null")
  void lastPage() {
    CursorResponse<Item> r = CursorResponse.of(items(3), 3, i -> i.createdAt().toString(), Item::id, 3, "createdAt", SortDirection.DESCENDING);
    assertThat(r.data()).hasSize(3);
    assertThat(r.hasNext()).isFalse();
    assertThat(r.nextCursor()).isNull();
    assertThat(r.nextIdAfter()).isNull();
  }

  @Test
  @DisplayName("조회 결과가 없으면 빈 목록")
  void empty() {
    CursorResponse<Item> r = CursorResponse.of(List.of(), 20, i -> i.createdAt().toString(), Item::id, 0, "createdAt", SortDirection.ASCENDING);
    assertThat(r.data()).isEmpty();
    assertThat(r.hasNext()).isFalse();
  }

  // --- JSON 직렬화 / 요청 바인딩 형태 확인 (프론트 계약)
  record Req(String cursor, UUID idAfter, Integer limit, String sortBy, SortDirection sortDirection) {
  }

  @RestController
  static class C {
    @GetMapping("/items")
    CursorResponse<Item> list(@ModelAttribute Req req) {
      return CursorResponse.of(items(req.limit() + 1), req.limit(), i -> i.createdAt().toString(), Item::id, 99, req.sortBy(), req.sortDirection());
    }
  }

  @Test
  @DisplayName("JSON 형태: 최상위에 data, nextCursor, nextIdAfter, hasNext, totalCount, sortBy, sortDirection")
  void json() throws Exception {
    MockMvc mvc = MockMvcBuilders.standaloneSetup(new C()).build();
    mvc.perform(get("/items").param("limit", "2").param("sortBy", "createdAt").param("sortDirection", "DESCENDING")
            .param("cursor", "2026-01-01T00:00:00Z").param("idAfter", UUID.randomUUID().toString()))
        .andDo(print())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(2))
        .andExpect(jsonPath("$.hasNext").value(true))
        .andExpect(jsonPath("$.nextCursor").isString())
        .andExpect(jsonPath("$.nextIdAfter").isString())
        .andExpect(jsonPath("$.totalCount").value(99))
        .andExpect(jsonPath("$.sortBy").value("createdAt"))
        .andExpect(jsonPath("$.sortDirection").value("DESCENDING"));
  }
}
