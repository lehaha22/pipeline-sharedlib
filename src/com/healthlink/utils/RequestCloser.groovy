package com.healthlink.utils

import static com.healthlink.utils.TimeoutHandler.promptAfterTimeout

class RequestCloser implements Serializable {

    /**
     * 在 timeoutSeconds 秒内，每隔 5 秒检查一次“未关闭请求”。
     * - 如果检测到已全部关闭则立刻返回；
     * - 超时后弹框人工介入。
     *
     * @param steps             Jenkins steps 上下文
     * @param timeoutSeconds    最大等待时间（秒）
     */
    static void execute(def steps, int timeoutSeconds,String healthCheckCmd="your-cli health-check",int checkIntervalSeconds = 5) {
        boolean closed = false

        try {
            steps.timeout(time: timeoutSeconds, unit: 'SECONDS') {
                steps.waitUntil {
                    steps.echo "[RequestCloser] 检查未关闭请求…:${healthCheckCmd}"
                    // returnStatus 0 = 有未关闭请求，非 0 = 无（已关闭）
                    boolean hasOpen = (steps.sh(script: healthCheckCmd, returnStatus: true) == 0)
                    if (!hasOpen) {
                        steps.echo "[RequestCloser] 全部请求已关闭"
                        closed = true
                        return true
                    }
                    steps.echo "[RequestCloser] 还有未关闭请求，5s 后重试…"
                    steps.sleep time:checkIntervalSeconds, unit: 'SECONDS'
                    return false
                }
            }
        } catch (org.jenkinsci.plugins.workflow.steps.FlowInterruptedException e) {
            // 超时自动捕获
            steps.echo "[RequestCloser] 等待超时（${timeoutSeconds}s），退出轮询。异常: ${e.toString()}"
        }

        if (!closed) {
            promptAfterTimeout(steps, timeoutSeconds, "关闭请求阶段")
        }
    }
}