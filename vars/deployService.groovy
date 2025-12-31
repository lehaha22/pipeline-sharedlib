import com.healthlink.utils.Tools

def call(Map config = [:]) {
    def utils = new Tools()
    // 1️⃣ 动态环境：从 config.deployEnv 里取（Jenkinsfile 里传进来），默认 'test'
    String envName = (config.deployEnv).toString()
    if (!config.deploy.containsKey(envName)) {
        utils.printMsg("❌ 不支持的环境：${envName}，请在 prod,test,pre,dev 中选择", 'red')
        return
    }
    // 2️⃣ 取出 host 列表
    List<String> hostList = config.deploy[envName].host
    if (!hostList) {
        utils.printMsg("❌ 环境 ${envName} 下没有配置任何 host，请检查 config.deploy.${envName}.host", 'red')
        return
    }

    // 3️⃣ 生成 ansible_hosts 内容并写文件
    String deployHostText = "[all]\n" + hostList.join('\n')
    writeFile file: 'ansible_hosts', text: deployHostText
    utils.printMsg("🗒️ 已生成 ansible_hosts：\n${deployHostText}", 'green')

    def playbookName = config.playbookName
    def playbookHealthName = config.playbookHealthName
    def playbookYmlText = libraryResource(playbookName)
    def playbookYmlHealthText = libraryResource(playbookHealthName)
    writeFile file: 'playbook.yml', text: playbookYmlText
    writeFile file: 'healthCheck.yml', text: playbookYmlHealthText
    utils.printMsg("🗒️ 已生成 playbook.yml：\n${playbookYmlText}", 'green')
    utils.printMsg("🗒️ 已生成 healthCheck.yml：\n${playbookYmlHealthText}", 'green')

    hostList.each { host ->
        // 获取部署环境配置
        def deployConfig = config.deploy[envName]
        
        // 获取配置值（优先使用环境下的参数，否则使用默认参数）
        def getConfigValue = { String key ->
            // 检查环境下配置是否存在且对应值有效
            if (deployConfig && deployConfig[key] != null && deployConfig[key] != "") {
                utils.printMsg("✔️ 使用环境下的配置：${key} = ${deployConfig[key]}",'green')
                return deployConfig[key]
            }
            utils.printMsg("✔️ 使用默认配置：${key} = ${config[key]}",'green')
            // 否则使用默认参数
            return config[key]
        }
        
        // 一次性获取所有配置值
        def appDeployPath = getConfigValue('appDeployPath')
        def appRunUser = getConfigValue('appRunUser')
        def appStartCmd = getConfigValue('appStartCmd')
        def appPidCmd = getConfigValue('appPidCmd')
        def healthCheckUrl = getConfigValue('healthCheckUrl')

        if (config.adjustElb){
            stage('Adjust ELB Weight') {
                config.elb.each { entry ->
                    entry.each { protocol, elbConf ->
                        // protocol = "http" or "https"
                        utils.printMsg("→ Adjusting ELB weight for protocol: ${protocol} on host ${host}",'green')
                        adjustElbPermissions(
                            region: elbConf.region,
                            listenerId: elbConf.listenerId,
                            poolId: elbConf.poolId,
                            address: host,
                            weight: 0,
                            projectId: elbConf.projectId
                        )
                    }
                }
            }
        }

        if (config.requestClose) {
            stage('Request Close') {
                // 一次性检查，若有未关闭则弹框人工确认,总超时 60s(暂时弃用)
                // closeRequest(
                //     totalTimeoutSeconds: 60,
                //     healthCheckCommand:  "bash -c 'sleep 30; exit 0'",
                //     checkIntervalSeconds:  5
                // )
                utils.printMsg(">> 参数 WAIT_FOR_MINUTE=true，开始等待 5 分钟…",'green')
                sleep time: 5, unit: 'MINUTES'
                utils.printMsg(">> 等待结束",'green')
            }
        }

        if (config.doDeploy) {
            stage("Deploy to ${host}") {
                try {
                    env.ANSIBLE_VERBOSITY = 1
                    sendCardNotification(
                        type      : 'deploy',
                        product   : config.projectName,
                        service   : config.serviceName,
                        machine   : "${host}",
                        stageName : '部署',
                        success   : null,
                        hookUrl   : config.hookUrl
                    )
                    utils.printMsg("部署到 ${host}",'green')
                    ansiblePlaybook(
                        playbook: "playbook.yml",
                        forks: 1,
                        inventory: "ansible_hosts",
                        limit: "${host}",
                        credentialsId: config.ansibleCredential,
                        extraVars: [
                            workspace: [value: "${env.WORKSPACE}", hidden: false],
                            appPidCmd: [value: appPidCmd, hidden: false],
                            buildFileFullPath: [value: config.buildFileFullPath, hidden: false],
                            appRunUser: [value: appRunUser, hidden: false],
                            appDeployPath: [value: appDeployPath, hidden: false],
                            appStartCmd: [value: appStartCmd, hidden: false]
                        ]
                    )
                    if (healthCheckUrl?.trim()) {
                        utils.printMsg("健康检测 ${host}", 'green')
                        def healthCheckCommand = """
                        ansible-playbook healthCheck.yml \
                        --inventory ansible_hosts \
                        --limit ${host} \
                        --extra-vars "workspace=${env.WORKSPACE} health_check_url=${healthCheckUrl}"
                        """
                        healthCheck(
                            totalTimeoutSeconds: 300,
                            command: healthCheckCommand,
                            projectName: config.projectName,
                            serviceName: config.serviceName,
                            machine: host,
                            hookUrl: config.hookUrl,
                            emergencyAlert: config.emergencyAlert,
                            emergencyHookUrl: config.emergencyHookUrl
                        )
                    } else {
                        utils.printMsg("跳过健康检测：未配置 healthCheckUrl", 'blue')
                    }
                    sendCardNotification(
                        type      : 'deploy',
                        product   : config.projectName,
                        service   : config.serviceName,
                        machine   : "${host}",
                        stageName : '部署',
                        success   : true,
                        hookUrl   : config.hookUrl
                    )
                } catch (e) {
                    sendCardNotification(
                        type      : 'deploy',
                        product   : config.projectName,
                        service   : config.serviceName,
                        machine   : "${host}",
                        stageName : '部署',
                        success   : false,
                        hookUrl   : config.hookUrl,
                        blueOceanUrl : config.jenkinsUrl
                    )
                    throw e
                }
            }
        }

        // stage('Health Check') {
        //     // 一次性检查，若有未关闭则弹框人工确认
        //     healthCheck(
        //         totalTimeoutSeconds: 300,
        //         checkIntervalSeconds:5,
        //         healthCheckUrl:config.deploy.test.healthCheckUrl
        //     )
        // }

        if (config.recoverElb) {
            stage('Recovery ELB Weight') {
                config.elb.each { entry ->
                    entry.each { protocol, elbConf ->
                        // protocol = "http" or "https"
                        utils.printMsg("→ Adjusting ELB weight for protocol: ${protocol} on host ${host}",'green')
                        adjustElbPermissions(
                            region: elbConf.region,
                            listenerId: elbConf.listenerId,
                            poolId: elbConf.poolId,
                            address: host,
                            weight: 1,
                            projectId: elbConf.projectId
                        )
                    }
                }
            }
        }
    }
}
