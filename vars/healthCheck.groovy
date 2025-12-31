import com.healthlink.utils.HealthChecker

def call(Map params = [:]) {
    int timeout = params.get('totalTimeoutSeconds', 300)
    String command = params.get('command')
    if (!command) {
        error "Missing required parameter: command"
    }
    
    // 提取告警配置
    Map alertConfig = [
        projectName: params.get('projectName'),
        serviceName: params.get('serviceName'),
        machine: params.get('machine'),
        hookUrl: params.get('hookUrl'),
        emergencyAlert: params.get('emergencyAlert', false),
        emergencyHookUrl: params.get('emergencyHookUrl')
    ]
    
    HealthChecker.execute(this, timeout, command, alertConfig)
}