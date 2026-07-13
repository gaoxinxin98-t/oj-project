-- bitoj business database minimal rebuild script.
-- Use this only when the original bitoj business database has no backup.
-- It rebuilds table structure and minimal seed data; it cannot recover old users,
-- questions, exams, submissions, or messages.

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS bitoj DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE bitoj;

CREATE TABLE IF NOT EXISTS tb_sys_user (
  user_id BIGINT UNSIGNED NOT NULL COMMENT '管理员用户id',
  user_account VARCHAR(20) NOT NULL COMMENT '管理员账号',
  nick_name VARCHAR(20) DEFAULT NULL COMMENT '昵称',
  password CHAR(60) NOT NULL COMMENT 'BCrypt密码',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (user_id),
  UNIQUE KEY uk_tb_sys_user_account (user_account)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_question (
  question_id BIGINT UNSIGNED NOT NULL COMMENT '题目id',
  title VARCHAR(50) NOT NULL COMMENT '题目标题',
  difficulty TINYINT NOT NULL COMMENT '题目难度 1简单 2中等 3困难',
  time_limit BIGINT NOT NULL COMMENT '时间限制 ms',
  space_limit BIGINT NOT NULL COMMENT '空间限制 byte',
  content TEXT NOT NULL COMMENT '题目内容',
  question_case TEXT COMMENT '隐藏判题用例JSON',
  default_code TEXT NOT NULL COMMENT '默认代码',
  main_fuc TEXT NOT NULL COMMENT 'main函数',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (question_id),
  KEY idx_tb_question_difficulty (difficulty),
  KEY idx_tb_question_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_exam (
  exam_id BIGINT UNSIGNED NOT NULL COMMENT '竞赛id',
  title VARCHAR(50) NOT NULL COMMENT '竞赛标题',
  start_time DATETIME NOT NULL COMMENT '竞赛开始时间',
  end_time DATETIME NOT NULL COMMENT '竞赛结束时间',
  status TINYINT NOT NULL DEFAULT 0 COMMENT '发布状态 0未发布 1已发布',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (exam_id),
  KEY idx_tb_exam_status_time (status, start_time, end_time),
  KEY idx_tb_exam_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_exam_question (
  exam_question_id BIGINT UNSIGNED NOT NULL COMMENT '竞赛题目关系id',
  question_id BIGINT UNSIGNED NOT NULL COMMENT '题目id',
  exam_id BIGINT UNSIGNED NOT NULL COMMENT '竞赛id',
  question_order INT NOT NULL COMMENT '题目顺序',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (exam_question_id),
  UNIQUE KEY uk_tb_exam_question_exam_question (exam_id, question_id),
  KEY idx_tb_exam_question_exam_order (exam_id, question_order),
  KEY idx_tb_exam_question_question (question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_user (
  user_id BIGINT UNSIGNED NOT NULL COMMENT 'C端用户id',
  nick_name VARCHAR(20) DEFAULT NULL COMMENT '用户昵称',
  head_image VARCHAR(255) DEFAULT NULL COMMENT '用户头像',
  sex TINYINT DEFAULT NULL COMMENT '性别 1男 2女',
  phone CHAR(11) NOT NULL COMMENT '手机号',
  code CHAR(6) DEFAULT NULL COMMENT '验证码',
  email VARCHAR(50) DEFAULT NULL COMMENT '邮箱',
  wechat VARCHAR(50) DEFAULT NULL COMMENT '微信号',
  school_name VARCHAR(50) DEFAULT NULL COMMENT '学校',
  major_name VARCHAR(50) DEFAULT NULL COMMENT '专业',
  introduce VARCHAR(255) DEFAULT NULL COMMENT '个人介绍',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '用户状态 0拉黑 1正常',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (user_id),
  UNIQUE KEY uk_tb_user_phone (phone),
  KEY idx_tb_user_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_user_exam (
  user_exam_id BIGINT UNSIGNED NOT NULL COMMENT '用户竞赛关系id',
  user_id BIGINT UNSIGNED NOT NULL COMMENT '用户id',
  exam_id BIGINT UNSIGNED NOT NULL COMMENT '竞赛id',
  score INT UNSIGNED DEFAULT 0 COMMENT '得分',
  exam_rank INT UNSIGNED DEFAULT NULL COMMENT '排名',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (user_exam_id),
  UNIQUE KEY uk_tb_user_exam_user_exam (user_id, exam_id),
  KEY idx_tb_user_exam_exam_rank (exam_id, exam_rank)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_user_submit (
  submit_id BIGINT UNSIGNED NOT NULL COMMENT '提交记录id',
  user_id BIGINT UNSIGNED NOT NULL COMMENT '用户id',
  question_id BIGINT UNSIGNED NOT NULL COMMENT '题目id',
  exam_id BIGINT UNSIGNED DEFAULT NULL COMMENT '竞赛id',
  program_type TINYINT NOT NULL COMMENT '代码类型 0 Java 1 C++ 2 Go',
  user_code TEXT NOT NULL COMMENT '用户代码',
  pass TINYINT NOT NULL DEFAULT 0 COMMENT '0未通过 1通过',
  exe_message VARCHAR(500) NOT NULL DEFAULT '' COMMENT '执行结果',
  score INT NOT NULL DEFAULT 0 COMMENT '得分',
  case_judge_res TEXT COMMENT '逐用例判题结果JSON',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (submit_id),
  KEY idx_tb_user_submit_user_question_exam (user_id, question_id, exam_id),
  KEY idx_tb_user_submit_question (question_id),
  KEY idx_tb_user_submit_exam_user (exam_id, user_id),
  KEY idx_tb_user_submit_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_message_text (
  text_id BIGINT UNSIGNED NOT NULL COMMENT '消息内容id',
  message_title VARCHAR(50) NOT NULL COMMENT '消息标题',
  message_content VARCHAR(500) NOT NULL COMMENT '消息内容',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (text_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_message (
  message_id BIGINT UNSIGNED NOT NULL COMMENT '消息id',
  text_id BIGINT UNSIGNED NOT NULL COMMENT '消息内容id',
  send_id BIGINT UNSIGNED NOT NULL COMMENT '发送人id',
  rec_id BIGINT UNSIGNED NOT NULL COMMENT '接收人id',
  create_by BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '创建人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_by BIGINT UNSIGNED DEFAULT NULL COMMENT '更新人',
  update_time DATETIME DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (message_id),
  KEY idx_tb_message_rec_time (rec_id, create_time),
  KEY idx_tb_message_text (text_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS tb_test (
  test_id VARCHAR(64) NOT NULL COMMENT '测试id',
  title VARCHAR(100) DEFAULT NULL COMMENT '标题',
  content VARCHAR(500) DEFAULT NULL COMMENT '内容',
  PRIMARY KEY (test_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS ai_request_log (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  ip VARCHAR(64),
  scene VARCHAR(64) NOT NULL,
  question_id BIGINT,
  submission_id BIGINT,
  provider VARCHAR(64),
  model_name VARCHAR(128),
  prompt_tokens INT DEFAULT 0,
  completion_tokens INT DEFAULT 0,
  total_tokens INT DEFAULT 0,
  status VARCHAR(32) NOT NULL,
  error_message VARCHAR(512),
  latency_ms BIGINT,
  created_time DATETIME NOT NULL,
  KEY idx_ai_request_log_user_time (user_id, created_time),
  KEY idx_ai_request_log_scene_time (scene, created_time),
  KEY idx_ai_request_log_question (question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT INTO tb_sys_user
  (user_id, user_account, nick_name, password, create_by, create_time)
VALUES
  (1, 'admin', '管理员', '$2a$10$S0hCQni3rpH/NObOlIFnWO9LOkyRgunMs34rX9UpGe2FENd1yke/m', 1, NOW())
ON DUPLICATE KEY UPDATE
  user_account = VALUES(user_account),
  nick_name = VALUES(nick_name),
  password = VALUES(password);

INSERT INTO tb_question
  (question_id, title, difficulty, time_limit, space_limit, content, question_case, default_code, main_fuc, create_by, create_time)
VALUES
  (
    1001,
    '两数之和',
    1,
    1000,
    134217728,
    '<p>给定两个整数，输出它们的和。</p>',
    '[{"input":"1 2","output":"3"},{"input":"4 5","output":"9"}]',
    'public class Solution {\n    public static int twoSum(int var0, int var1) {\n        return var0 + var1;\n    }\n}',
    'public static void main(String[] args) {\n    int var0 = Integer.parseInt(args[0]);\n    int var1 = Integer.parseInt(args[1]);\n    System.out.println(twoSum(var0, var1));\n}',
    1,
    NOW()
  )
ON DUPLICATE KEY UPDATE
  title = VALUES(title),
  difficulty = VALUES(difficulty),
  time_limit = VALUES(time_limit),
  space_limit = VALUES(space_limit),
  content = VALUES(content),
  question_case = VALUES(question_case),
  default_code = VALUES(default_code),
  main_fuc = VALUES(main_fuc);
