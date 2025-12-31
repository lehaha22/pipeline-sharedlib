#!/usr/bin/env groovy

/**
 * cloneCode step
 *
 * @param config.repoUrl          (required) Git repository URL
 * @param config.branch           (optional) Git branch (e.g. '/main'), defaults to '/main'
 * @param config.credentialsId    (optional) Jenkins credential ID for Git, defaults to env.gitAuth
 * @param config.stageName        (optional) Stage name, defaults to 'Clone Code'
 */

def call(Map config = [:]) {
    // Set defaults
    String branch        = config.branch        ?: '*/test'
    String repoUrl       = config.repoUrl       ?: error("cloneCode: 'repoUrl' is required")
    String credentialsId = config.credentialsId ?: env.gitAuth
    String stageName     = config.stageName     ?: 'Clone ProjectConfig Code'

    stage(stageName) {

        // Perform checkout
        checkout([
            $class: 'GitSCM',
            branches: [[ name: branch ]],
            doGenerateSubmoduleConfigurations: false,
            extensions: [
                [ $class: 'CleanBeforeCheckout' ]
            ],
            userRemoteConfigs: [[
                url:           repoUrl,
                credentialsId: credentialsId
            ]]
        ])
    }
}