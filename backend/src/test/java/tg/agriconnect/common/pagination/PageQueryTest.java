package tg.agriconnect.common.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import tg.agriconnect.common.error.BusinessException;

class PageQueryTest {

    private static final Map<String, String> ALLOWED = Map.of("createdAt", "createdAt", "name", "displayName");
    private static final Sort DEFAULT = Sort.by(Sort.Direction.DESC, "createdAt");

    @Test
    void defaultsToFirstPageOfTwenty() {
        PageQuery query = new PageQuery(null, null, null);

        assertThat(query.page()).isZero();
        assertThat(query.size()).isEqualTo(20);
        assertThat(query.toPageable(ALLOWED, DEFAULT).getSort()).isEqualTo(DEFAULT);
    }

    @Test
    void translatesAllowedSortFields() {
        assertThat(new PageQuery(2, 10, "name,desc").toPageable(ALLOWED, DEFAULT))
                .isEqualTo(PageRequest.of(2, 10, Sort.by(Sort.Direction.DESC, "displayName")));
        assertThat(new PageQuery(0, 10, "name").sortOr(ALLOWED, DEFAULT))
                .isEqualTo(Sort.by(Sort.Direction.ASC, "displayName"));
        assertThat(new PageQuery(3, 25, null).offset()).isEqualTo(75);
    }

    @Test
    void rejectsSortFieldsThatAreNotAllowed() {
        assertThatThrownBy(() -> new PageQuery(0, 10, "passwordHash").sortOr(ALLOWED, DEFAULT))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Tri non autorisé");
    }

    @Test
    void pageResponseComputesTotalsAndMaps() {
        PageResponse<Integer> fromList = PageResponse.of(List.of(1, 2), new PageQuery(1, 2, null), 5);
        assertThat(fromList.totalPages()).isEqualTo(3);
        assertThat(fromList.map(i -> "#" + i).items()).containsExactly("#1", "#2");

        PageResponse<String> fromPage = PageResponse.of(new PageImpl<>(List.of("a"), PageRequest.of(0, 10), 1));
        assertThat(fromPage).isEqualTo(new PageResponse<>(List.of("a"), 0, 10, 1, 1));
        assertThat(PageResponse.of(List.of(), new PageQuery(0, 20, null), 0).totalPages())
                .isZero();
    }
}
