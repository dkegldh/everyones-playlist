package com.jin.everyonesplaylist.global.pagination;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

public record CursorResponse<T>(
    List<T> data,
    String nextCursor,
    UUID nextIdAfter,
    boolean hasNext,
    long totalCount,
    String sortBy,
    SortDirection sortDirection
) {

  /**
   * limit + 1건으로 조회한 결과로 커서 응답을 만든다.
   * 조회 결과가 limit보다 많으면 다음 페이지가 있다고 보고, 초과한 1건은 응답에서 제외한다.
   */
  public static <T> CursorResponse<T> of(
      List<T> fetched,
      int limit,
      Function<T, String> cursorExtractor,
      Function<T, UUID> idExtractor,
      long totalCount,
      String sortBy,
      SortDirection sortDirection
  ) {
    boolean hasNext = fetched.size() > limit;
    List<T> data = hasNext ? List.copyOf(fetched.subList(0, limit)) : List.copyOf(fetched);

    String nextCursor = null;
    UUID nextIdAfter = null;
    if(hasNext) {
      T last = data.get(data.size() - 1);
      nextCursor = cursorExtractor.apply(last);
      nextIdAfter = idExtractor.apply(last);
    }
    return new CursorResponse<>(data, nextCursor, nextIdAfter, hasNext, totalCount, sortBy, sortDirection);
  }
}
