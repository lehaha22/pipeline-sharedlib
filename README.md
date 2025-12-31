# Jenkins 共享库：可插拔的 CI/CD 流水线

[Jenkins 共享库](https://www.jenkins.io/doc/book/pipeline/shared-libraries/)，旨在提供一套标准化、可重用的 CI/CD 流水线步骤，以简化和统一项目的构建、部署和发布流程。

## 目录结构

```
.
├── README.md
├── resources/                          # 存放流水线所需的资源文件、模板和脚本
│   ├── elb_adjust.py
│   ├── healthCheck.yml
│   ├── playbook.yml
│   └── podTemplate.yaml
├── src/                                # 存放核心工具类和辅助函数
│   └── com/healthlink/
│       ├── elb/
│       │   └── AdjustElbPermissions.groovy
│       ├── git/
│       │   └── GitUtil.groovy
│       ├── sendmsg/
│       │   └── SendFeishuMsg.groovy
│       └── utils/
│           ├── HealthChecker.groovy
│           ├── RequestCloser.groovy
│           ├── TimeoutHandler.groovy
│           └── Tools.groovy
└── vars/                               # 存放全局流水线步骤 (steps)
    ├── adjustElbPermissions.groovy
    ├── agentAny.groovy
    ├── cloneCode.groovy
    ├── closeRequest.groovy
    ├── deployService.groovy
    ├── generatePodTemplate.groovy
    ├── healthCheck.groovy
    ├── loadProjectConfig.groovy
    ├── pipelineK8s.groovy
    ├── pipelineLoad.groovy
    └── sendCardNotification.groovy
```

## 使用方法

1.  在 Jenkins 的 "Manage Jenkins" -> "Configure System" -> "Global Pipeline Libraries" 中添加此仓库。

    - **Name**: `pipeline-sharedlib` (或您希望的任何名称)
    - **Default version**: `main` (或指定的分支/tag)
    - **Retrieval method**: "Modern SCM" -> "Git"
    - **Project Repository**: `https://git.xxx.com/devops/jenkins-pipeline/pipeline-sharedlib.git`

2.  在项目的 `Jenkinsfile` 中，通过 `@Library` 注解引用该共享库。

## Jenkinsfile 示例

```groovy
@Library('pipeline-sharedlib') _

// 调用 vars/pipelineK8s.groovy 中定义的流水线
pipelineK8s {
    // 在这里可以覆盖 pipelineK8s 中定义的默认参数
    // 例如：
    // branch = 'develop'
    // deployEnv = 'staging'
}
```

或者，您可以根据需求，在 `Jenkinsfile` 中自由组合 `vars` 目录下的各个步骤，实现自定义流水线。

```groovy
@Library('pipeline-sharedlib') _

pipeline {
    agent any

    parameters {
        string(name: 'BRANCH', defaultValue: 'main', description: '需要构建的分支')
    }

    stages {
        stage('1. 加载配置') {
            steps {
                script {
                    // 加载项目配置文件
                    def projectConfig = loadProjectConfig()
                    // 将配置传递给后续步骤
                }
            }
        }
        stage('2. 克隆代码') {
            steps {
                cloneCode(branch: params.BRANCH)
            }
        }
        stage('3. 部署服务') {
            steps {
                deployService()
            }
        }
        stage('4. 健康检查') {
            steps {
                healthCheck()
            }
        }
        stage('5. 发送通知') {
            steps {
                sendCardNotification(status: 'SUCCESS', text: "部署成功！")
            }
        }
    }
    post {
        failure {
            sendCardNotification(status: 'FAILURE', text: "部署失败！")
        }
    }
}
```

## 主要流程步骤 (`vars/*.groovy`)

`vars` 目录下的每个文件都定义了一个可在 `Jenkinsfile` 中直接调用的全局函数。

- `pipelineK8s.groovy`: 核心的 Kubernetes 部署流水线，封装了从代码克隆到部署、健康检查的完整流程。
- `pipelineLoad.groovy`: 用于加载和解析项目特定的流水线配置。
- `loadProjectConfig.groovy`: 加载项目的配置文件（如 `pipeline.yaml`）。
- `cloneCode.groovy`: 克隆指定的 Git 仓库和分支。
- `generatePodTemplate.groovy`: 根据 `resources/podTemplate.yaml` 生成用于 Jenkins Agent 的 Pod 模板。
- `deployService.groovy`: 执行服务部署，可能调用 `kubectl` 或 `ansible` (`resources/playbook.yml`)。
- `healthCheck.groovy`: 对部署后的服务进行健康检查。
- `adjustElbPermissions.groovy`: 调整华为云 ELB 的访问权限，通常在部署前后执行。
- `closeRequest.groovy`: 在部署前，确保线上没有正在处理的请求。
- `sendCardNotification.groovy`: 向飞书等通讯工具发送格式化的卡片通知。
- `agentAny.groovy`: 定义一个通用的 `agent any` 阶段。

## 核心工具库 (`src/`)

`src` 目录提供了面向对象的辅助类，供 `vars` 中的步骤调用。

- `com.healthlink.git.GitUtil`: 封装了 Git 相关的操作。
- `com.healthlink.sendmsg.SendFeishuMsg`: 封装了调用飞书机器人 API 的逻辑。
- `com.healthlink.elb.AdjustElbPermissions`: 调用 `resources/elb_adjust.py` 脚本，实现对 ELB 权限的调整。
- `com.healthlink.utils.*`: 提供一系列通用工具类：
  - `HealthChecker`: 健康检查的具体实现。
  - `RequestCloser`: 关闭请求的逻辑实现。
  - `TimeoutHandler`: 处理超时逻辑。
  - `Tools`: 其他通用工具函数。

## 资源文件 (`resources/`)

`resources` 目录存放流水线运行所需的静态文件、模板和外部脚本。

- `podTemplate.yaml`: Jenkins Kubernetes 插件使用的 Pod 模板，用于动态创建 Agent。
- `playbook.yml`: Ansible Playbook，用于自动化部署任务。
- `healthCheck.yml`: 健康检查相关的配置文件。
- `elb_adjust.py`: 用于调整华为云 ELB 权限的 Python 脚本。
