package com.bite.friend.service.question.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bite.common.core.constants.Constants;
import com.bite.common.core.domain.TableDataInfo;
import com.bite.common.core.enums.ResultCode;
import com.bite.common.security.exception.ServiceException;
import com.bite.friend.domain.ai.vo.AiQuestionContextVO;
import com.bite.friend.domain.question.Question;
import com.bite.friend.domain.question.dto.QuestionQueryDTO;
import com.bite.friend.domain.question.vo.QuestionDetailVO;
import com.bite.friend.domain.question.vo.QuestionVO;
import com.bite.friend.manager.QuestionCacheManager;
import com.bite.friend.mapper.question.QuestionMapper;
import com.bite.friend.mapper.user.UserSubmitMapper;
import com.bite.friend.service.question.IQuestionService;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class QuestionServiceImpl implements IQuestionService {

    @Autowired
    private QuestionMapper questionMapper;

    @Autowired
    private UserSubmitMapper userSubmitMapper;

    @Autowired
    private QuestionCacheManager questionCacheManager;

    @Override
    public TableDataInfo list(QuestionQueryDTO questionQueryDTO) {
        PageHelper.startPage(questionQueryDTO.getPageNum(), questionQueryDTO.getPageSize());
        List<Question> questionList = questionMapper.selectList(buildQueryWrapper(questionQueryDTO));
        if (CollectionUtil.isEmpty(questionList)) {
            return TableDataInfo.empty();
        }
        List<QuestionVO> questionVOList = BeanUtil.copyToList(questionList, QuestionVO.class);
        long total = new PageInfo<>(questionList).getTotal();
        return TableDataInfo.success(questionVOList, total);
    }

    @Override
    public List<QuestionVO> hotList() {
        Long total = questionCacheManager.getHostListSize();
        List<Long> hotQuestionIdList;
        if (total == null || total <= 0) {
            PageHelper.startPage(Constants.HOST_QUESTION_LIST_START, Constants.HOST_QUESTION_LIST_END);
            hotQuestionIdList = userSubmitMapper.selectHostQuestionList();
            questionCacheManager.refreshHotQuestionList(hotQuestionIdList);
        } else {
            hotQuestionIdList = questionCacheManager.getHostList();
        }
        return assembleQuestionVOList(hotQuestionIdList);
    }

    @Override
    public QuestionDetailVO detail(Long questionId) {
        QuestionDetailVO questionDetailVO = new QuestionDetailVO();
        Question question = questionMapper.selectById(questionId);
        if (question == null) {
            return null;
        }
        BeanUtil.copyProperties(question, questionDetailVO);
        return questionDetailVO;
    }

    @Override
    public String preQuestion(Long questionId) {
        Long listSize = questionCacheManager.getListSize();
        if (listSize == null || listSize <= 0) {
            questionCacheManager.refreshCache();
        }
        return questionCacheManager.preQuestion(questionId).toString();
    }

    @Override
    public String nextQuestion(Long questionId) {
        Long listSize = questionCacheManager.getListSize();
        if (listSize == null || listSize <= 0) {
            questionCacheManager.refreshCache();
        }
        return questionCacheManager.nextQuestion(questionId).toString();
    }

    @Override
    public AiQuestionContextVO aiQuestionContext(Long questionId) {
        // 1. 查询题目基础信息，作为 AI 解释和提示的输入。
        Question question = questionMapper.selectById(questionId);
        if (question == null) {
            throw new ServiceException(ResultCode.FAILED_NOT_EXISTS);
        }
        // 2. 先复用实体字段，再移除不应该给 AI 的内容。
        AiQuestionContextVO contextVO = new AiQuestionContextVO();
        BeanUtil.copyProperties(question, contextVO);
        // 这些字段可能包含判题数据或平台脚手架，AI 只需要可见题面即可。
        contextVO.setQuestionCase(null);
        contextVO.setDefaultCode(null);
        contextVO.setMainFuc(null);
        return contextVO;
    }

    private LambdaQueryWrapper<Question> buildQueryWrapper(QuestionQueryDTO questionQueryDTO) {
        LambdaQueryWrapper<Question> queryWrapper = new LambdaQueryWrapper<>();
        if (questionQueryDTO.getDifficulty() != null) {
            queryWrapper.eq(Question::getDifficulty, questionQueryDTO.getDifficulty());
        }
        if (StrUtil.isNotBlank(questionQueryDTO.getKeyword())) {
            String keyword = questionQueryDTO.getKeyword();
            queryWrapper.and(wrapper -> wrapper.like(Question::getTitle, keyword)
                    .or()
                    .like(Question::getContent, keyword));
        }
        queryWrapper.orderByDesc(Question::getCreateTime);
        return queryWrapper;
    }

    private List<QuestionVO> assembleQuestionVOList(List<Long> hotQuestionIdList) {
        if (CollectionUtil.isEmpty(hotQuestionIdList)) {
            return new ArrayList<>();
        }
        List<QuestionVO> resultList = new ArrayList<>();
        for (Long questionId : hotQuestionIdList) {
            QuestionVO questionVO = new QuestionVO();
            QuestionDetailVO detail = detail(questionId);
            questionVO.setTitle(detail.getTitle());
            resultList.add(questionVO);
        }
        return resultList;
    }
}
