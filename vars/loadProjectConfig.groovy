import com.healthlink.git.GitUtil

def call(String project, String service, Map options = [:]) {
    def token = options.token ?: error("GitLab Token 不能为空！")
    def branch = options.branch ?: 'main'
    def repo = 'https://git.xxx.com/devops/jenkins-pipeline/project-conf.git'

    def repoDir = GitUtil.cloneRepo(this,repo, token, branch)
    def filePath = "${repoDir}/${project}/${service}.yaml"
    def yamlText = readFile(filePath)
    def result = readYaml(text: yamlText)

    dir(repoDir) {
        deleteDir()
    }

    return result
}
