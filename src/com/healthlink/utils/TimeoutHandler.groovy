package com.healthlink.utils

class TimeoutHandler implements Serializable {

    /**
     * 超时后弹框人工介入
     *
     * @param steps            Jenkins steps 上下文
     * @param timeoutSeconds   限时（秒）
     * @param message          弹框文字
     */
    static void promptAfterTimeout(def steps, int timeoutSeconds, String message) {
       def userChoice = steps.input(
            id: "ManualIntervention_${UUID.randomUUID()}",
            message: "⚠️ ${message}（已超出 ${timeoutSeconds} 秒）,是否继续？",
            ok: '提交',
            submitter: 'admin',   // 可选：指定哪些人可以点击“继续执行”
            parameters: [
                    steps.choice(
                        name: '确认',
                        choices: ['是', '否'],
                        description: '人工接入,请选择是否继续'
                    )
                ]
        )
        // 根据用户选择决定流程走向
        if (userChoice != '是') {
               steps.error("选择不继续执行，流程终止。")
        }
    }
}