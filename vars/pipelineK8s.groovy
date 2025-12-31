import com.healthlink.utils.Tools

/**
 * 主入口：一行调用，所有参数都会在构建参数页展示
 */
def call(Map config = [:]) {
  def utils = new Tools()

  pipeline {
    agent {
      kubernetes {
        cloud 'haas-it-devops'
        yaml generatePodTemplate(config.buildVersion)
      }
    }

    // 配置流水线本身属性
    options {
      timestamps()
      disableConcurrentBuilds()
      buildDiscarder(logRotator(numToKeepStr: '30'))
    }

    stages {
      stage('Test') {
        when { expression { params.TEST } }
        steps {
          echo "🧪 Running tests on ${params.REPO_URL}@${params.REPO_BRANCH}"
        }
      }

      stage('Load Config') {
        steps {
          script {
            this.configMap = loadProjectConfig(config.projectName, config.serviceName, [
              token : config.gitAuth,
              branch: 'master'
            ])
            this.branchToUse = configMap.gitBranch[config.deployEnv]
            if (!branchToUse) {
              error "未能从 configMap.gitBranch 中获取到分支名，请检查配置和传入的 deployEnv"
            }


            // --- hookUrl 解析逻辑 ---
            def resolveHookUrl = { cfgMap, deployEnv ->
              def raw = cfgMap?.hookUrl
              if (!raw) return null

              if (raw instanceof Map) {
                if (raw[deployEnv]) return raw[deployEnv]
                return null
              }
              if (raw instanceof String) return raw
              return null
            }

            this.hookUrl = resolveHookUrl(configMap, config.deployEnv)

            if (!this.hookUrl) {
              utils.printMsg("⚠️ 未解析到有效的 hookUrl，后续通知将跳过或使用传入的 config.hookUrl", 'red')
            } else {
              try {
                def u = new URL(this.hookUrl)
                if (!['http','https'].contains(u.protocol)) {
                  utils.printMsg("⚠️ hookUrl 协议不支持: ${this.hookUrl}", 'red')
                  this.hookUrl = null
                } else {
                  utils.printMsg("✔️ 使用的 hookUrl（针对 ${config.deployEnv}）: ${this.hookUrl}", 'green')
                }
              } catch (e) {
                utils.printMsg("⚠️ hookUrl 格式不正确: ${this.hookUrl}", 'red')
                this.hookUrl = null
              }
            }
            // --- end hookUrl 解析 ---


            // --- elb 解析逻辑 ---
            def resolveElb = { cfgMap, deployEnv ->
              def raw = cfgMap?.elb
              if (!raw) return null

              if (raw instanceof Map) {
                // 优先按环境取
                def forEnv = raw[deployEnv]
                if (!forEnv) return null

                // 如果单条 entry（Map），转为 list 便于统一处理
                if (forEnv instanceof Map) return [forEnv]
                if (forEnv instanceof List) return forEnv
                // 其他类型，忽略
                return null
              }

              // 如果是原先的全局 list（向后兼容）
              if (raw instanceof List) return raw

              // 其他情况（比如单条 Map）也支持一下
              if (raw instanceof Map) return [raw]

              return null
            }

            // 校验每个 elb 配置项是否包含关键字段（可选）
            def validateElbEntries = { elbList ->
              if (!elbList) return []
              def valid = []
              elbList.each { e ->
                def entry = e
                // 把 http/https 提取出来做统一检查
                if (entry.http) entry = entry.http
                if (entry.https) entry = entry.https

                def missing = []
                if (!entry.region) missing << 'region'
                if (!entry.listenerId) missing << 'listenerId'
                if (!entry.poolId) missing << 'poolId'
                if (!entry.projectId) missing << 'projectId'
                // weight 是可选的，但通常需要，默认 0
                if (missing) {
                  utils.printMsg("⚠️ ELB 配置缺失字段: ${missing.join(', ')} in ${entry}", 'red')
                }
                // 兼容新逻辑：不再要求 memberId，优先用 address 解析；若未提供 address，将在部署阶段按 host 传递
                if (!entry.address && entry.memberId) {
                  utils.printMsg("ℹ️ 检测到 legacy 字段 memberId=${entry.memberId}，现已不再需要，将改为通过 address 自动解析", 'blue')
                }
                if (!entry.address && !entry.memberId) {
                  utils.printMsg("ℹ️ 未提供 address/memberId，部署时将使用目标主机 IP 作为 address", 'blue')
                }
                valid << e
              }
              return valid
            }

            this.elbResolved = resolveElb(configMap, config.deployEnv)
            if (!this.elbResolved) {
              utils.printMsg("⚠️ 未解析到针对 ${config.deployEnv} 的 elb 配置，若需要请在配置中增加 elb.${config.deployEnv}", 'red')
            } else {
              utils.printMsg("✔️ 解析到 ${config.deployEnv} 的 elb 配置: ${this.elbResolved}", 'green')
              this.elbResolved = validateElbEntries(this.elbResolved)
            }
            // --- end elb 解析 ---


            def appName = configMap.appName
            utils.printMsg("✔️ 当前项目名：${appName}", 'green')
            utils.printMsg("✔️ 构建的分支：${branchToUse}", 'green')
            utils.printMsg("✔️ 加载的配置：${configMap}", 'green')
            //获取blueOcean的URl
            this.encodedJobName = java.net.URLEncoder.encode(env.JOB_NAME, "UTF-8")
            this.jenkinsUrl = "https://jenkins.healthlink.cn/blue/organizations/jenkins/${encodedJobName}/activity"

          }
        }
      }

      stage('Clone Code') {
        when {
          expression {
            return configMap.isGitClone.toBoolean()
          }
        }
        steps {
          script {
            cloneCode(
              repoUrl:       configMap.gitPath,
              branch:        branchToUse,
              credentialsId: config.gitAuth
            )
          }
        }
      }

      stage('Build') {
        when {
          expression {
            return configMap.isBuild.toBoolean()
          }
        }
        steps {
          container(config.container) {
            script {
              def mvnCommand = configMap.mvnCmd

              sendCardNotification(
                type      : 'build',
                product   : config.projectName,
                service   : config.serviceName,
                branch    : branchToUse,
                stageName : '构建',
                success   : null,
                hookUrl   : hookUrl
              )

              try {
                sh "${mvnCommand}"
                sendCardNotification(
                  type      : 'build',
                  product   : config.projectName,
                  service   : config.serviceName,
                  branch    : branchToUse,
                  stageName : '构建',
                  success   : true,
                  hookUrl   : hookUrl
                )
              } catch (e) {
                sendCardNotification(
                  type         : 'build',
                  product      : config.projectName,
                  service      : config.serviceName,
                  branch       : branchToUse,
                  stageName    : '构建',
                  success      : false,
                  hookUrl      : hookUrl,
                  blueOceanUrl : jenkinsUrl,
                )
                throw e
              }
            }
          }
        }
      }


      stage('Wait for Status') {
        when {
          expression {
            return configMap.isWaitStatus.toBoolean()
          }
        }
        steps {
           script {
             waitForStatus(
                 serviceId: config.serviceName,
                 env: config.deployEnv,
                 url: "http://120.46.46.5:6022/status",
                 token: "FXGJkrdlxMVgqYRfQIygsMSR"
                        )
                    }
                }
          }


      stage('Deploy') {
        when {
          expression {
            return configMap.isDeploy.toBoolean()
          }
        }
        steps {
          container('python-ansible') {
            script {
              // 部署阶段
              // 将所有开关一并传给 deployService
              def svcConfig = configMap ?: [:]
              svcConfig << [
                adjustElb    : configMap.isDeployAdjustElb.toBoolean(),
                requestClose : configMap.isDeployRequestClose.toBoolean(),
                doDeploy     : configMap.isDeployDeployHost.toBoolean(),
                recoverElb   : configMap.isDeployRecoverElb.toBoolean(),
                deployEnv    : config.deployEnv,
                projectName  : config.projectName,
                serviceName  : config.serviceName,
                jenkinsUrl   : jenkinsUrl,
                hookUrl      : hookUrl,
                elb          : elbResolved
              ]
              deployService(svcConfig)
            }
          }
        }
      }
    }

    post {
      success {
        script {
          utils.printMsg("✅ Pipeline succeeded", 'green')
        }
      }
      failure {
        script {
          utils.printMsg("❌ Pipeline failed", 'red')
        }
      }
    }
  }
}
