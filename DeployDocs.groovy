@Library('util') _l2
def jbake_maven_project = 'jbake-maven'
def website_root = 'docs'
def website_subdir = ''

pipeline {
    agent any
    options {
        quietPeriod 0
        disableConcurrentBuilds()
    }
    stages {
        stage('Setup') {
            steps {
                script {
                    currentBuild.description = "Commit ${env.GIT_COMMIT[0..7]} branch $env.GIT_BRANCH Node $env.NODE_NAME"
                    switch (env.GIT_BRANCH) {
                        case ["master", "main"]:
                            break
                        default:
                            // previews share the Flow Logix web site preview host
                            website_root = 'pullrequest_flowlogix/docs'
                            website_subdir = "/$env.GIT_BRANCH"
                    }
                }
            }
        }
        stage('Maven - JBake') {
            steps {
                sh """
                ${java25()}
                export MAVEN_OPTS="\$MAVEN_OPTS --add-opens java.base/sun.nio.ch=ALL-UNNAMED \
                    --add-opens java.base/java.io=ALL-UNNAMED"
                mvn -B -C -ntp process-resources -Dsass.skip=true -f ${env.WORKSPACE}/${jbake_maven_project}/
                """
            }
        }
        stage('Publish - Web Host') {
            steps {
                sh """
                ssh ${websiteHost()} mkdir -p /var/flowlogix/html/${website_root}${website_subdir}
                rsync -aH --delete-after ${env.WORKSPACE}/$jbake_maven_project/target/output/ \
                    ${websiteHost()}:/var/flowlogix/html/${website_root}${website_subdir}/
                """
            }
        }
    }

    post {
        success {
            script {
                if (website_subdir as boolean) {
                    githubNotify description: 'Preview Changes Link', context: 'CI/deploy-preview', status: 'SUCCESS',
                        targetUrl: "https://pullrequest.flowlogix.com/docs$website_subdir"
                }
            }
        }
    }
}
