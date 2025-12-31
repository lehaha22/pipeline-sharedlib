import com.healthlink.utils.RequestCloser

def call(Map params = [:]) {
    int timeout = params.get('totalTimeoutSeconds', 300)
    String cmd = (String) params.get('healthCheckCommand', 'your-cli health-check')
    int interval = (int) params.get('checkIntervalSeconds', 5)
    RequestCloser.execute(this, timeout,cmd, interval)
}

