import com.healthlink.utils.Tools

def call(String productServer, String envFlag = ''){
    def utils = new Tools()

    if (productServer == "" || productServer == null) {
        utils.printMsg('项目入口信息不存在，请检查pipeline配置','red')
        return
    }
    // 限制允许的环境范围
    def allowedEnvs = ['test', 'dev', 'pre', 'prod']
    if (!envFlag?.trim()) {
        utils.printMsg('环境标识未传入，请在 pipelineLoad 中指定环境 [test, dev, pre, prod]，例如：pipelineLoad("test/springBoot", "test")', 'red')
        return
    } else if (!allowedEnvs.contains(envFlag)) {
        utils.printMsg("非法环境标识：${envFlag}，仅支持：${allowedEnvs.join(', ')}", 'red')
        return
    }
    // 读取流水线默认配置
    def productInfo = productServer.split("/")
    if (productInfo[0] == "" || productInfo[0] == null) {
        utils.printMsg('项目信息不存在，请检查pipeline入口配置','red')
        return
    }
    if (productInfo[1] == "" || productInfo[1] == null) {
        utils.printMsg('服务信息不存在，请检查pipeline入口配置','red')
        return
    }
    utils.printMsg("项目名称：${productInfo[0]},服务名称：${productInfo[1]},环境标识：${envFlag}",'green')

    // 定义公共参数
    // 定义配置Map
    def config = [
        projectName: productInfo[0],
        serviceName: productInfo[1],
        gitAuth: "git",
        ansibleCredential: "xxxx-xxxx-xxxx-xxxx-xxxxx",
        deployEnv: envFlag
    ]


    // 获取 YAML 配置
    def yamlConfig = utils.getConfig(config.projectName, config.serviceName)
    if (yamlConfig == null) {
        utils.printMsg("无法加载 YAML 配置，流程终止", 'red')
        return
    }

    // 将 YAML 配置合并到 config 中
    config.buildVersion = yamlConfig.buildVersion
    utils.printMsg(config.buildVersion,'green')
    if (yamlConfig.container) {
        config.container = yamlConfig.container
        utils.printMsg(config.container,'green')
    }


    // 定义产品构建节点
    def productYMKJ = ["abc", "cbd", "aaa", "bb"]
    def productYMPH = ["a", "b","c"]

    if (productInfo[0] in productYMKJ) {
         utils.printMsg("agent 10.1.5.8 running",'green')
         agentAny(config)
    }else if  (productInfo[0] in productYMPH) {
         utils.printMsg("agent k8s pod running",'green')
         pipelineK8s(config)
    }else {
         utils.printMsg("The product does not have a matching agent running",'red')
         return
    }

}
return this
