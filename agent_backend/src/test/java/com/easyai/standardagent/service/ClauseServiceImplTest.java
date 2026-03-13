package com.easyai.standardagent.service;

import com.easyai.standardagent.domain.Clause;
import com.easyai.standardagent.dto.ClauseSearchRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.repository.ClauseRepository;
import com.easyai.standardagent.service.impl.ClauseServiceImpl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

/**
 * 条款服务单元测试。
 */
class ClauseServiceImplTest {

    private final ClauseRepository clauseRepository = Mockito.mock(ClauseRepository.class);
    private final ClauseServiceImpl clauseService = new ClauseServiceImpl(clauseRepository);

    @Test
    void shouldGetById() {
        Mockito.when(clauseRepository.selectById(1L))
            .thenReturn(new Clause(1L, "条款标题", "条款内容"));

        var result = clauseService.getById(1L);

        Assertions.assertEquals(1L, result.id());
        Assertions.assertEquals("条款标题", result.title());
    }

    @Test
    void shouldThrowWhenClauseNotFound() {
        Mockito.when(clauseRepository.selectById(99L)).thenReturn(null);

        Assertions.assertThrows(BusinessException.class, () -> clauseService.getById(99L));
    }

    @Test
    void shouldSearchByKeyword() {
        Mockito.when(clauseRepository.selectList(Mockito.any()))
            .thenReturn(List.of(new Clause(1L, "质量管理", "内容A")));

        var result = clauseService.search(new ClauseSearchRequest("质量"));

        Assertions.assertEquals(1, result.size());
        Assertions.assertEquals("质量管理", result.get(0).title());
    }
}
