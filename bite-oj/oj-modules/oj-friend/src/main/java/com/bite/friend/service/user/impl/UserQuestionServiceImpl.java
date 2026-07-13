package com.bite.friend.service.user.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.alibaba.fastjson2.JSON;
import com.bite.api.RemoteJudgeService;
import com.bite.api.domain.UserExeResult;
import com.bite.api.domain.dto.JudgeSubmitDTO;
import com.bite.api.domain.vo.UserQuestionResultVO;
import com.bite.common.core.constants.Constants;
import com.bite.common.core.domain.R;
import com.bite.common.core.enums.ProgramType;
import com.bite.common.core.enums.QuestionResType;
import com.bite.common.core.enums.ResultCode;
import com.bite.common.core.utils.ThreadLocalUtil;
import com.bite.common.security.exception.ServiceException;
import com.bite.friend.domain.ai.vo.AiSubmissionContextVO;
import com.bite.friend.domain.question.Question;
import com.bite.friend.domain.question.QuestionCase;
import com.bite.friend.domain.user.UserSubmit;
import com.bite.friend.domain.user.dto.UserSubmitDTO;
import com.bite.friend.mapper.question.QuestionMapper;
import com.bite.friend.mapper.user.UserSubmitMapper;
import com.bite.friend.rabbit.JudgeProducer;
import com.bite.friend.service.user.IUserQuestionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class UserQuestionServiceImpl implements IUserQuestionService {

    @Autowired
    private QuestionMapper questionMapper;

    @Autowired
    private UserSubmitMapper userSubmitMapper;

    @Autowired
    private RemoteJudgeService remoteJudgeService;

    @Autowired
    private JudgeProducer judgeProducer;

    @Override
    public R<UserQuestionResultVO> submit(UserSubmitDTO submitDTO) {
        Integer programType = submitDTO.getProgramType();
        if (ProgramType.JAVA.getValue().equals(programType)) {
            //按照java逻辑处理
            JudgeSubmitDTO judgeSubmitDTO = assembleJudgeSubmitDTO(submitDTO);
            return remoteJudgeService.doJudgeJavaCode(judgeSubmitDTO);
        }
        throw new ServiceException(ResultCode.FAILED_NOT_SUPPORT_PROGRAM);
    }

    @Override
    public boolean rabbitSubmit(UserSubmitDTO submitDTO) {
        Integer programType = submitDTO.getProgramType();
        if (ProgramType.JAVA.getValue().equals(programType)) {
            //按照java逻辑处理
            JudgeSubmitDTO judgeSubmitDTO = assembleJudgeSubmitDTO(submitDTO);
            judgeProducer.produceMsg(judgeSubmitDTO);
            return true;
        }
        throw new ServiceException(ResultCode.FAILED_NOT_SUPPORT_PROGRAM);
    }

    @Override
    public UserQuestionResultVO exeResult(Long examId, Long questionId, String currentTime) {
        Long userId = ThreadLocalUtil.get(Constants.USER_ID, Long.class);
        UserSubmit userSubmit = userSubmitMapper.selectCurrentUserSubmit(userId, examId, questionId, currentTime);
        UserQuestionResultVO resultVO = new UserQuestionResultVO();
        if (userSubmit == null) {
            resultVO.setPass(QuestionResType.IN_JUDGE.getValue());
        } else {
            resultVO.setSubmitId(userSubmit.getSubmitId());
            resultVO.setPass(userSubmit.getPass());
            resultVO.setExeMessage(userSubmit.getExeMessage());
            if (StrUtil.isNotEmpty(userSubmit.getCaseJudgeRes())) {
                resultVO.setUserExeResultList(JSON.parseArray(userSubmit.getCaseJudgeRes(), UserExeResult.class));
            }
        }
        return resultVO;
    }

    @Override
    public AiSubmissionContextVO aiSubmissionContext(Long questionId, Long submissionId) {
        // 1. 从线程上下文取当前登录用户，保证只能读取自己的提交。
        Long userId = ThreadLocalUtil.get(Constants.USER_ID, Long.class);
        // 2. 用 submitId + questionId + userId 精确定位提交记录。
        UserSubmit userSubmit = userSubmitMapper.selectOne(new LambdaQueryWrapper<UserSubmit>()
                .eq(UserSubmit::getSubmitId, submissionId)
                .eq(UserSubmit::getQuestionId, questionId)
                .eq(UserSubmit::getUserId, userId));
        if (userSubmit == null) {
            throw new ServiceException(ResultCode.FAILED_NOT_EXISTS);
        }
        // 3. 复制提交上下文后，立刻把判题明细改成安全摘要。
        AiSubmissionContextVO contextVO = new AiSubmissionContextVO();
        BeanUtil.copyProperties(userSubmit, contextVO);
        contextVO.setCaseJudgeRes(buildSafeCaseJudgeSummary(userSubmit.getCaseJudgeRes()));
        return contextVO;
    }

    private String buildSafeCaseJudgeSummary(String caseJudgeRes) {
        // 发送给 AI 前先把逐用例明细压缩为通过/未通过摘要。
        // 禁止暴露隐藏用例的输入、期望输出和实际输出。
        if (StrUtil.isBlank(caseJudgeRes)) {
            return "无逐用例判题明细。";
        }
        try {
            List<UserExeResult> resultList = JSON.parseArray(caseJudgeRes, UserExeResult.class);
            if (CollectionUtil.isEmpty(resultList)) {
                return "无逐用例判题明细。";
            }
            int passedCount = 0;
            StringBuilder caseStatus = new StringBuilder();
            for (int index = 0; index < resultList.size(); index++) {
                UserExeResult result = resultList.get(index);
                boolean passed = normalizeOutput(result.getOutput()).equals(normalizeOutput(result.getExeOutput()));
                if (passed) {
                    passedCount++;
                }
                if (index > 0) {
                    caseStatus.append("；");
                }
                caseStatus.append("用例").append(index + 1).append(": ").append(passed ? "通过" : "未通过");
            }
            return "共" + resultList.size()
                    + "个用例，通过" + passedCount
                    + "个，未通过" + (resultList.size() - passedCount)
                    + "个。" + caseStatus + "。原始输入、期望输出和实际输出已隐藏。";
        } catch (Exception exception) {
            log.warn("Failed to sanitize AI case judge result", exception);
            return "判题明细解析失败，原始用例数据已隐藏。";
        }
    }

    private String normalizeOutput(String output) {
        return StrUtil.trimToEmpty(output).replace("\r\n", "\n");
    }

    private JudgeSubmitDTO assembleJudgeSubmitDTO(UserSubmitDTO submitDTO) {
        Long questionId = submitDTO.getQuestionId();
        Question question = questionMapper.selectById(questionId);
        if (question == null) {
            throw new ServiceException(ResultCode.FAILED_NOT_EXISTS);
        }
        JudgeSubmitDTO judgeSubmitDTO = new JudgeSubmitDTO();
        BeanUtil.copyProperties(question, judgeSubmitDTO);
        judgeSubmitDTO.setUserId(ThreadLocalUtil.get(Constants.USER_ID, Long.class));
        judgeSubmitDTO.setExamId(submitDTO.getExamId());
        judgeSubmitDTO.setProgramType(submitDTO.getProgramType());
        judgeSubmitDTO.setUserCode(codeConnect(submitDTO.getUserCode(), question.getMainFuc()));
        List<QuestionCase> questionCaseList = JSONUtil.toList(question.getQuestionCase(), QuestionCase.class);
        List<String> inputList = questionCaseList.stream().map(QuestionCase::getInput).toList();
        judgeSubmitDTO.setInputList(inputList);
        List<String> outputList = questionCaseList.stream().map(QuestionCase::getOutput).toList();
        judgeSubmitDTO.setOutputList(outputList);
        return judgeSubmitDTO;
    }

    private String codeConnect(String userCode, String mainFunc) {
        String targetCharacter = "}";
        int targetLastIndex = userCode.lastIndexOf(targetCharacter);
        if (targetLastIndex != -1) {
            return userCode.substring(0, targetLastIndex) + "\n" + mainFunc + "\n" + userCode.substring(targetLastIndex);
        }
        throw new ServiceException(ResultCode.FAILED);
    }
}
