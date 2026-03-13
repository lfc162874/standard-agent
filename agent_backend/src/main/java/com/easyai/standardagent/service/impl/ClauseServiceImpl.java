package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.domain.Clause;
import com.easyai.standardagent.dto.ClauseSearchRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.repository.ClauseRepository;
import com.easyai.standardagent.service.ClauseService;
import com.easyai.standardagent.vo.ClauseVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 条款问答业务实现。
 */
@Service
@RequiredArgsConstructor
public class ClauseServiceImpl implements ClauseService {

    private final ClauseRepository clauseRepository;

    /**
     * 查询条款详情。
     * 使用只读事务，避免无意义的写锁开销。
     */
    @Override
    @Transactional(readOnly = true)
    public ClauseVo getById(Long id) {
        Clause clause = clauseRepository.selectById(id);
        if (clause == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "条款不存在: " + id);
        }
        return toVo(clause);
    }

    /**
     * 简化版关键词搜索实现。
     * 当前通过 MyBatis-Plus 的 LIKE 查询演示，后续可替换为 ES/RAG 检索。
     */
    @Override
    @Transactional(readOnly = true)
    public List<ClauseVo> search(ClauseSearchRequest request) {
        String keyword = request.question().trim();
        LambdaQueryWrapper<Clause> wrapper = new LambdaQueryWrapper<Clause>()
            .like(Clause::getTitle, keyword)
            .or()
            .like(Clause::getContent, keyword);

        return clauseRepository.selectList(wrapper)
            .stream()
            .map(this::toVo)
            .toList();
    }

    /**
     * 领域对象转换为返回对象。
     */
    private ClauseVo toVo(Clause clause) {
        return new ClauseVo(clause.getId(), clause.getTitle(), clause.getContent());
    }
}
