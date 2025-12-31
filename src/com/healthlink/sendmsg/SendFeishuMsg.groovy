package com.healthlink.sendmsg
import groovy.json.JsonOutput
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


/**
 * 通用飞书卡片通知工具类
 */
class SendFeishuMsg implements Serializable {
    def steps
    private static final DateTimeFormatter TF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    SendFeishuMsg(def steps) {
        this.steps = steps
    }

    /**
     * 发送HTTP请求（直接使用 httpRequest）
     */
    def sendMsg(String url, Map msgBody) {
        String payload = JsonOutput.toJson(msgBody)
        steps.echo "[CardNotifier] Sending payload: ${payload}"
        steps.httpRequest(
            httpMode: 'POST',
            url: url,
            requestBody: payload,
            contentType: 'APPLICATION_JSON'
        )
    }

    /**
     * 获取基础消息模板
     */
    def getMsgTemplate(String stageName) {
        return [
            msg_type: 'interactive',
            card: [
                config: [ wide_screen_mode: true ],
                header: [
                    template: 'green',
                    title: [ content: "📢流水线执行通知-【${stageName}】", tag: 'plain_text' ]
                ],
                elements: []
            ]
        ]
    }





    /**
     * 填充分支信息（构建用）
     */
    def fillBuildBranchInfo(Map body, String product, String service, String branch) {
        body.card.elements.add(0, [
            tag: 'div',
            fields: [
                [ is_short: true, text: [ tag: 'lark_md', content: "📌**项目：** ${product}/${service}" ] ],
                [ is_short: true, text: [ tag: 'lark_md', content: "📝**分支：** ${branch}" ] ]
            ]
        ])
        return body
    }

    /**
     * 填充部署目标信息（部署用）
     */
    def fillDeployTargetInfo(Map body, String product, String service, String machine) {
        body.card.elements.add(0, [
            tag: 'div',
            fields: [
                [ is_short: true, text: [ tag: 'lark_md', content: "📌**项目：** ${product}/${service}" ] ],
                [ is_short: true, text: [ tag: 'lark_md', content: "📲**部署机器：** ${machine}" ] ]
            ]
        ])
        return body
    }



    /**
     * 添加阶段开始标记
     */
    def fillStageStart(Map body, String stageName) {
        String now = LocalDateTime.now().format(TF)
        // 分隔线
        body.card.elements << [ tag: 'hr' ]
        body.card.elements << [
            tag: 'div',
            fields: [
                [ is_short: true, text: [ tag: 'lark_md', content: "⏳**阶段开始：** ${stageName}" ] ],
                [ is_short: true, text: [ tag: 'lark_md', content: "🕐**时间：** ${now}" ] ]
            ]
        ]
        return body
    }


    /**
     * 添加阶段执行结果
     */
    def fillStageResult(Map body, String stageName, boolean success) {
        String now = LocalDateTime.now().format(TF)
//         if (!body.card.elements.find { it.tag == 'div' && it.fields[0].text.content.contains('阶段开始') }) {
//             body.card.elements << [ tag: 'hr' ]
//         }
        body.card.elements << [ tag: 'hr' ]
        body.card.elements << [
            tag: 'div',
            fields: [
                [ is_short: true, text: [ tag: 'lark_md', content: "🧰**阶段：** ${stageName}" ] ],
                [ is_short: true, text: [ tag: 'lark_md', content: "🕐**时间：** ${now}" ] ],
                [ tag: 'hr' ],
                [ is_short: true, text: [ tag: 'lark_md', content: "🔍**结果：** ${success ? '成功' : '失败'}" ] ]
            ]
        ]
        if (!success) {
            body.card.header.template = 'red'
        }
        return body
    }

    /**
     * 添加BlueOcean按钮链接
     */
    def fillBlueOceanButton(Map body, String url) {
        body.card.elements << [ tag: 'action',
            actions: [
                [ tag: 'button', type: 'primary', text: [ tag: 'plain_text', content: '👉查看BlueOcean' ], url: url ]
            ]
        ]
        return body
    }

    /**
     * 添加Input链接
     */
    def fillInputUrl(Map body, String url) {
        body.card.elements << [ tag: 'action',
            actions: [
                [ tag: 'button', type: 'primary', text: [ tag: 'plain_text', content: '🍀打开Input' ], url: url ]
            ]
        ]
        return body
    }


}
