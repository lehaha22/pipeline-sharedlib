import com.healthlink.sendmsg.SendFeishuMsg

/**
 * sendCardNotification
 *
 * 通用飞书卡片发送步骤，简化在 Pipeline 中的调用。
 *
 * 调用示例：
 *   sendCardNotification(
 *       type: 'deploy',                // 'build' 或 'deploy'
 *       product: 'myApp',              // 项目名，仅 build 时使用
 *       service: 'backend',            // 服务名，仅 build 时使用
 *       branch: env.BRANCH_NAME,       // 分支名，仅 build 时使用
 *       machine: 'prod-server-01',     // 部署机器，仅 deploy 时使用
 *       stageName: '部署',              // 阶段名称
 *       success: currentBuild.currentResult == 'SUCCESS',
 *       hookUrl: params.FEISHU_HOOK_URL // 飞书 Hook URL
 *   )
 */
def call(Map args) {
    // 初始化 CardNotifier
    def notifier = new SendFeishuMsg(this)
    // 获取基础模板
    def msg = notifier.getMsgTemplate(args.stageName)

    // 2. 填充上下文信息（分支或部署目标）
    switch(args.type) {
        case 'build':
            msg = notifier.fillBuildBranchInfo(msg, args.product, args.service,args.branch)
            break
        case 'deploy':
            msg = notifier.fillDeployTargetInfo(msg, args.product, args.service,args.machine)
            break
        default:
            error "Unsupported notification type: ${args.type}"
    }
    // 3. 根据 success 值，填充阶段开始或结束
    if (args.success == null) {
        msg = notifier.fillStageStart(msg, args.stageName)
    } else {
        msg = notifier.fillStageResult(msg, args.stageName, args.success)
    }
    // 4. 可选：添加 BlueOcean 按钮
    if (args.blueOceanUrl) {
        msg = notifier.fillBlueOceanButton(msg, args.blueOceanUrl)
    }

    // 5. 可选：添加 Input 链接
    if (args.InputUrl) {
        msg = notifier.fillInputUrl(msg, args.InputUrl)
    }



    // 5. 发送通知
    notifier.sendMsg(args.hookUrl, msg)
}
