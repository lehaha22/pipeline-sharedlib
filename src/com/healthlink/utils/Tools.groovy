package com.healthlink.utils
import groovy.json.JsonOutput
import java.net.URLEncoder
import org.yaml.snakeyaml.Yaml

def printMsg(value,color) {
    def colors = ['red'   : "\033[40;31m >>>>>>>>>>>${value}<<<<<<<<<<< \033[0m",
                 'blue'  : "\033[47;34m ${value} \033[0m",
                 'green' : "[1;32m>>>>>>>>>>${value}>>>>>>>>>>[m",
                 'green1' : "\033[40;32m >>>>>>>>>>>${value}<<<<<<<<<<< \033[0m" ]
    ansiColor('xterm') {
        println(colors[color])
    }
}

def getConfig(String projectName,
                        String serviceName,
                        String branch      = 'master',
                        String repoPath    = 'devops/jenkins-pipeline/project-conf',
                        String gitlabToken = 'xxx-xxx-xxx-xxx',
                        String gitlabBase  = 'https://git.xxx.com/api/v4') {


    def filePath  = "${projectName}/${serviceName}.yaml"
    def projectId = URLEncoder.encode(repoPath, 'UTF-8')
    def fileId    = URLEncoder.encode(filePath, 'UTF-8')
    def apiUrl    = "${gitlabBase}/projects/${projectId}/repository/files/${fileId}/raw?ref=${branch}"


    def resp = httpRequest(
        httpMode:           'GET',
        url:                apiUrl,
        quiet:              true,
        consoleLogResponseBody: false,
        customHeaders:      [[name: 'PRIVATE-TOKEN', value: gitlabToken]],
        validResponseCodes: '200'
    )

    if (resp.status != 200) {
        error "读取配置失败：HTTP ${resp.status}"
    }

    return new Yaml().load(resp.content)
}
