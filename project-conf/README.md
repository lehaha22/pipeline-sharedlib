# CI/CD 流水线配置文档 - Demo Backend Service

## 1. 简介
本文档详细描述了 **Demo Backend Service** (`demo-backend-service`) 的自动化构建与部署配置。该流水线基于 Java 8 环境，集成了代码编译、制品分发、服务管控以及基于 ELB 的无损发布流程。

## 2. 流水线核心策略

| 阶段 | 状态 | 说明 |
| :--- | :--- | :--- |
| **代码拉取** | ✅ 开启 | 从 Git 仓库拉取指定分支代码 |
| **编译构建** | ✅ 开启 | 使用 `mvn` 容器及 `mvnd` 加速构建 |
| **ELB 摘除** | ✅ 开启 | **部署前自动将节点权重置为 0，实现流量平滑切换** |
| **部署阶段** | ✅ 开启 | 停止旧进程 -> 分发新包 -> 启动新进程 |
| **ELB 恢复** | ✅ 开启 | **健康检查通过后，自动恢复节点权重** |

## 3. 分支管理与环境映射

请根据下表将代码提交至对应分支以触发部署：

| 环境 (Environment) | 对应分支 (Branch) | 部署策略 | 通知渠道 |
| :--- | :--- | :--- | :--- |
| **Prod (生产)** | `master` | 双节点高可用部署，高性能 JVM 参数 | 飞书群 |
| **Test (测试)** | `test` | 单节点部署 | 飞书群 |
| **Pre (预发)** | `pre` | 单节点部署 | - |
| **Dev (开发)** | `dev` | 单节点部署 | 飞书群 |

## 4. 构建信息

* **构建工具**: Maven (JDK 8)
* **加速机制**: 使用 `mvnd` (Maven Daemon)
* **制品路径**: `./target/demo-backend-service.jar`
* **构建命令**:

    mvnd package -Dmaven.test.skip=true -U -e -X -B --settings /opt/settings/settings-nexus.xml

## 5. 部署环境详情

### 5.1 通用配置 (Default)
若特定环境未重写，将使用以下默认配置：
* **运行用户**: `www`
* **部署路径**: `/opt/app/demo-backend-service`
* **健康检查**: `http://127.0.0.1:8090/actuator/health`

### 5.2 生产环境 (Prod)
* **主机列表**:
  * `192.168.1.10`
  * `192.168.1.11`
* **运行用户**: `root` (注意：权限变更)
* **JVM 启动参数** (高性能配置):

    -Xms8192m -Xmx8192m 
    -XX:+HeapDumpOnOutOfMemoryError 
    -XX:HeapDumpPath=/opt/app/prod/demo-backend-service/Dump.hprof

* **部署路径**: `/opt/app/prod/demo-backend-service`

### 5.3 测试环境 (Test)
* **主机**: `192.168.2.10`
* **启动参数**: 标准 Spring Boot 启动参数
* **部署路径**: `/opt/app/demo-backend-service`

## 6. 负载均衡 (ELB) 配置

流水线配置了 **灰度发布/滚动更新** 逻辑。在部署过程中：
1.  **Request Close**: 调用云 API 摘除对应节点的 HTTP/HTTPS 监听器权重。
2.  **Deploy**: 执行应用重启。
3.  **Recover**: 待应用健康检查接口 (`/actuator/health`) 返回 200 后，恢复权重。

> **注意**: `Prod`, `Test`, `Dev` 环境均绑定了特定的 ELB 资源 ID (`listenerId`, `poolId`)，请勿随意更改配置文件中的 UUID。

## 7. 维护与排查

* **服务无法启动**: 检查 `out.txt` 日志，确认是否存在端口冲突或配置错误。
* **OOM 问题**: 生产环境 Dump 文件位于 `/opt/app/prod/demo-backend-service/Dump.hprof`。
* **通知缺失**: 检查 `hookUrl` 配置下的飞书 Token 是否过期。