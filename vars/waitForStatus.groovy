import groovy.json.JsonSlurper
import com.healthlink.utils.Tools

@NonCPS
def parseJson(String body) {
    def map = new JsonSlurper().parseText(body)
    return map.collectEntries { k, v -> [k.toString(), v] }  // 转为普通Map<String, Object>
}

def call(Map config = [:]) {
    def utils = new Tools()
    def urlBase = config.url ?: "http://1.1.1.1:6022/status"
    def token = config.token ?: "abc"
    def env = config.env ?: "test"
    def maxRetries = config.maxRetries ?: 2880
    def retryIntervalSeconds = config.retryInterval ?: 30
    def serviceId = config.serviceId ?: "default"

    int retryCount = 0

    while (true) {
        def response = httpRequest(
            httpMode: 'GET',
            customHeaders: [[name: 'token', value: token]],
            url: "${urlBase}/${serviceId}?env=${env}",
            quiet: true,
            consoleLogResponseBody: false,
            validResponseCodes: '200'
        )

        def body = response.getContent()
        def json = parseJson(body)
        def status = json['status']

        if (status == 'completed') {
            utils.printMsg("⏳ Status: ${status}", 'green')
            break
        } else if (status == 'pending') {
            utils.printMsg("⏳ Status: ${status}", 'green')
            utils.printMsg("⏳ Waiting for ${retryIntervalSeconds} seconds...", 'green')
            sleep time: retryIntervalSeconds, unit: 'SECONDS'
        } else {
            utils.printMsg("⏳ Status: ${status}, exiting...", 'red')
            break
        }

        retryCount++
        if (retryCount >= maxRetries) {
            error "Max retries reached. Last status: ${status}"
        }
    }
}
