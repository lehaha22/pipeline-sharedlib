package com.healthlink.git

class GitUtil implements Serializable {

    static String cloneRepo(def steps, String repoUrl, String credentialsId, String branch) {
        def repoDir = ".project-conf-${UUID.randomUUID().toString()}"

        steps.dir(repoDir) {
            steps.checkout([
                $class: 'GitSCM',
                branches: [[name: "*/${branch}"]],
                userRemoteConfigs: [[
                    url: repoUrl,
                    credentialsId: credentialsId
                ]],
                doGenerateSubmoduleConfigurations: false,
                submoduleCfg: [],
                extensions: []
            ])
        }
        return repoDir
    }
}