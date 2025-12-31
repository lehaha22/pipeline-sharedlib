import com.healthlink.utils.Tools
/**
 * 主入口：一行调用，所有参数都会在构建参数页展示
 */
def call(Map config = [:]) {
    def utils = new Tools()
    pipeline {
        agent {
            label "10.1.1.1"
        }

        // 加载编译环境
        tools {
            jdk config.buildVersion
            maven 'maven3_9'
        }

        // 配置流水线本身属性
        options {
            timestamps()
            disableConcurrentBuilds()
            buildDiscarder(logRotator(numToKeepStr: '30'))
        }

        stages {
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
                        def appName = configMap.appName
                        utils.printMsg("✔️ 当前项目名：${appName}",'green')
                        utils.printMsg("✔️ 构建的分支：${branchToUse}",'green')
                        utils.printMsg("✔️ 加载的配置：${configMap}",'green')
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
                    script {
                        def mvnCommand = configMap.mvnCmd
                        sendCardNotification(
                            type      : 'build',
                            product   : config.projectName,
                            service   : config.serviceName,
                            branch    : branchToUse,
                            stageName : '构建',
                            success   : null,
                            hookUrl   : configMap.hookUrl
                        )
                        try {
                            sh "${mvnCommand}"
                            sendCardNotification(
                                type      : 'build',
                                product   : config.projectName,
                                service   : config.serviceName,
                                branch    : branchToUse,
                                stageName : '构建',
                                success   : true,  // 或根据实际结果设置
                                hookUrl   : configMap.hookUrl
                            )
                        } catch (e) {
                            sendCardNotification(
                                type      : 'build',
                                product   : config.projectName,
                                service   : config.serviceName,
                                branch    : branchToUse,
                                stageName : '构建',
                                success   : false,
                                hookUrl   : configMap.hookUrl,
                                blueOceanUrl : jenkinsUrl
                            )
                            throw e
                        }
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
                    script {
                        // 部署阶段
                        // 将所有开关一并传给 deployService
                        def svcConfig = configMap ?: [:]
                        svcConfig << [
                            adjustElb   : configMap.isDeployAdjustElb.toBoolean(),
                            requestClose: configMap.isDeployRequestClose.toBoolean(),
                            doDeploy    : configMap.isDeployDeployHost.toBoolean(),
                            recoverElb  : configMap.isDeployRecoverElb.toBoolean(),
                            deployEnv   : config.deployEnv,
                            projectName : config.projectName,
                            serviceName : config.serviceName
                        ]
                        deployService(svcConfig)
                    }
                }
            }
        }
        post {
            success { script { utils.printMsg("✅ Pipeline succeeded",'green') }}
            failure { script { utils.printMsg("❌ Pipeline failed",'red') }}
        }
    }
}
