# 后端开发文档 - Easy标准智能体项目

---

# 一、项目概述

本文档为 AI 或开发人员提供后端开发规范及脚手架搭建指南，确保 Easy 标准智能体项目的后端开发统一规范、高效可维护。

目标：
- 搭建标准化 Spring Boot 后端项目脚手架
- 统一 API 路径、全局异常处理、返回封装、日志规范
- 按模块化开发，便于迭代与扩展
- 提供包命名、配置规范与公共工具封装

---

# 二、项目结构规范

## 2.1 包命名规范

基础包前缀：
```
com.easyai.standardagent
```
子模块建议：
```
controller   - 接口层
service      - 业务逻辑层
repository   - 数据访问层（DAO/Mapper）
domain       - 实体类
dto          - 数据传输对象
vo           - 前端返回对象
config       - 全局配置，如安全、数据库、缓存
exception    - 全局异常处理
util         - 工具类
agent        - Agent 工作流、工具调用封装
ai           - AI 模型接入逻辑
common       - 公共常量、通用枚举
```

## 2.2 模块化开发

1. **公共模块**：全局配置、异常处理、统一返回、日志拦截、常量定义
2. **功能模块**：
   - 条款问答模块
   - 差异分析模块
   - 标准生成模块
   - 实施建议模块
3. **AI 模块**：
   - 模型接入、RAG 调用
   - Agent 调度与工具调用
4. **基础模块**：
   - 数据库、缓存、ES 向量存储
   - 公共工具类、PDF/文档处理工具

---

# 三、脚手架搭建指南

## 3.1 创建 Spring Boot 项目

- Spring Boot 3.x
- Maven 或 Gradle 构建
- Java 17+
- 依赖示例：
```xml
<dependencies>
    <dependency>spring-boot-starter-web</dependency>
    <dependency>spring-boot-starter-data-jpa</dependency>
    <dependency>spring-boot-starter-security</dependency>
    <dependency>mybatis-plus-boot-starter</dependency>
    <dependency>spring-boot-starter-validation</dependency>
    <dependency>spring-boot-starter-cache</dependency>
    <dependency>elasticsearch-rest-high-level-client</dependency>
    <dependency>spring-boot-starter-aop</dependency>
    <dependency>lombok</dependency>
</dependencies>
```

## 3.2 全局统一 API 路径

- 所有接口统一前缀 `/agent-backend`
- REST 风格规范示例：
```
GET    /agent-backend/clauses/{id}        # 查询条款
POST   /agent-backend/clauses/search      # 条款问答
POST   /agent-backend/standards/diff      # 差异比对
POST   /agent-backend/standards/draft     # 生成标准草案
POST   /agent-backend/implementation      # 生成实施建议
```

## 3.3 全局异常处理

- 使用 `@RestControllerAdvice` 全局拦截
- 统一返回 JSON 格式
- 示例：
```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<?>> handleBusinessException(BusinessException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                             .body(new ApiResponse<>(false, null, e.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleException(Exception e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                             .body(new ApiResponse<>(false, null, "系统异常"));
    }
}
```

## 3.4 全局返回封装

- `ApiResponse<T>` 示例：
```java
public class ApiResponse<T> {
    private boolean success;
    private T data;
    private String message;

    public ApiResponse(boolean success, T data, String message) {
        this.success = success;
        this.data = data;
        this.message = message;
    }
}
```
- 所有接口统一封装，便于前端处理。

## 3.5 配置中心与公共信息

- `application.yml` 统一配置：数据库、Redis、ES、Agent 参数、日志级别
- 全局日志拦截器记录请求耗时、参数、用户信息
- 可扩展全局常量、枚举、权限模块

---

# 四、开发规范

1. **代码规范**
   - Java 命名使用驼峰，类名首字母大写
   - 接口返回统一 ApiResponse
   - Service 层尽量不依赖 Controller 逻辑
2. **事务管理**
   - @Transactional 注解用于写操作
3. **缓存规范**
   - Redis 缓存 key 命名统一模块前缀
4. **日志规范**
   - 使用 SLF4J + AOP 拦截记录 API 调用日志
5. **单元测试**
   - 每个 Service / Controller 提供单元测试
6. **异常处理**
   - 不允许在业务逻辑中直接抛 RuntimeException，统一包装为 BusinessException
7. **接口文档**
   - 使用 Swagger / Springdoc 自动生成接口文档

---

# 五、后续开发步骤

1. 搭建基础项目脚手架，创建包结构和公共模块
2. 完善全局异常处理与返回封装
3. 配置数据库 MySQL、Redis、ES 连接
4. 初始化 Agent 与 AI 模型接入基础模块
5. 按模块开发核心功能：
   - 条款问答模块
   - 差异分析模块
   - 标准生成模块
   - 实施建议模块
6. 编写单元测试与集成测试，确保模块可独立运行和组合运行

---

# 六、最佳实践建议

- 业务逻辑与框架逻辑严格分离
- 模块之间低耦合，高内聚
- 封装公共工具类和常量枚举，避免魔法字符串
- 使用 Docker 容器化部署，确保开发、测试、生产环境一致
- 定期生成接口文档，保持文档与代码同步

---

（文档结束）
