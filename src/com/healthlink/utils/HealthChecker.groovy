package com.healthlink.utils

import static com.healthlink.utils.TimeoutHandler.promptAfterTimeout

class HealthChecker implements Serializable {

    /**
     * 在 timeoutSeconds 秒内，每隔 5 秒做一次健康检查。
     * - 如果检查通过则立刻返回；
     * - 超时后弹框人工介入并发送告警。
     *
     * @param steps             Jenkins steps 上下文
     * @param timeoutSeconds    最大等待时间（秒）
     * @param command           健康检查命令
     * @param alertConfig       告警配置（可选）
     */
    static void execute(def steps, int timeoutSeconds, String command, Map alertConfig = [:]) {
        boolean healthy = false

        try {
            steps.timeout(time: timeoutSeconds, unit: 'SECONDS') {
                steps.waitUntil {
                    steps.echo "[HealthChecker] 执行健康检查…"
                    // returnStatus 0 = 通过，非 0 = 未通过
                    healthy = (steps.sh(script: command, returnStatus: true) == 0)
                    if (healthy) {
                        steps.echo "[HealthChecker] 健康检查通过"
                        return true
                    }
                    steps.echo "[HealthChecker] 未通过，5s 后重试…"
                    steps.sleep time: 5, unit: 'SECONDS'
                    return false
                }
            }
        } catch (org.jenkinsci.plugins.workflow.steps.FlowInterruptedException e) {
            // 超时自动捕获
             steps.echo "[HealthChecker] 等待超时（${timeoutSeconds}s），退出轮询。异常: ${e.toString()}"
        }

        if (!healthy) {
            // 发送健康检查失败告警
            if (alertConfig.hookUrl) {
                sendHealthCheckAlert(steps, timeoutSeconds, alertConfig)
            }
            
            // 触发人工弹框
            promptAfterTimeout(steps, timeoutSeconds, "健康检查阶段")
        }
    }
    
    /**
     * 发送健康检查失败告警
     */
    private static void sendHealthCheckAlert(def steps, int timeoutSeconds, Map alertConfig) {
        try {
            // 构建 Jenkins 输入页面 URL
            def jenkinsUrl = steps.env.JENKINS_URL ?: "https://jenkins.healthlink.cn"
            def jobName = steps.env.JOB_NAME ?: "unknown"
            def buildNumber = steps.env.BUILD_NUMBER ?: "unknown"
            def inputUrl = "${jenkinsUrl}job/${jobName}/${buildNumber}/input/"
            
            // 构建告警消息
            def currentTime = new Date().format("yyyy-MM-dd HH:mm:ss")
            def alertMessage = """
            健康检查失败告警
            时间: ${currentTime}
            超时时间: ${timeoutSeconds}秒
            Jenkins输入页面: ${inputUrl}
            项目: ${alertConfig.projectName ?: 'unknown'}
            服务: ${alertConfig.serviceName ?: 'unknown'}
            主机: ${alertConfig.machine ?: 'unknown'}
                        """.trim()
            
            steps.echo "[HealthChecker] 发送健康检查失败告警"
            steps.echo "[HealthChecker] 告警内容: ${alertMessage}"
            
            // 调用 sendCardNotification
            if (alertConfig.hookUrl) {
                steps.sendCardNotification(
                    type: 'deploy',
                    product: alertConfig.projectName ?: 'unknown',
                    service: alertConfig.serviceName ?: 'unknown',
                    machine: alertConfig.machine ?: 'unknown',
                    stageName: '健康检查',
                    success: false,
                    hookUrl: alertConfig.hookUrl,
                    InputUrl: inputUrl
                )
            }
            
            // 如果配置了紧急告警，发送额外通知
            if (alertConfig.emergencyAlert && alertConfig.emergencyHookUrl) {
                steps.echo "[HealthChecker] 发送紧急告警通知"
                steps.sendCardNotification(
                    type: 'deploy',
                    product: alertConfig.projectName ?: 'unknown',
                    service: alertConfig.serviceName ?: 'unknown',
                    machine: alertConfig.machine ?: 'unknown',
                    stageName: '健康检查失败-紧急告警',
                    success: false,
                    hookUrl: alertConfig.emergencyHookUrl,
                    InputUrl: inputUrl
                )
            }
            
        } catch (Exception e) {
            steps.echo "[HealthChecker] 发送告警失败: ${e.getMessage()}"
        }
    }
}