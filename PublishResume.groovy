@Library('util') _

def website_root = 'hope'
def website_subdir = ''
def targetUrlSuffix = 'hope.nyc.ny.us'
def webHostDir = ''
def renderUrl = 'https://apps.hope.nyc.ny.us/resume'

pipeline {
    agent any
    options {
        quietPeriod 0
        disableConcurrentBuilds()
    }
    
    stages {
        stage('Prep') {
            steps {
                script {
                    switch (env.GIT_BRANCH) {
                        case ["master", "main"]:
                            break
                        default:
                            website_root = "pullrequest_" + website_root
                            website_subdir = "/$env.GIT_BRANCH"
                            renderUrl = "https://pullrequest.$targetUrlSuffix$website_subdir/resume"
                    }
                    webHostDir = "/var/flowlogix/html/${website_root}${website_subdir}/resume"
                }
            }
        }
        stage('Maven - Asciidoc - convert to html/pdf') {
            steps {
                sh """ \
                set +x
                ${java25()}
                export MAVEN_OPTS="\$MAVEN_OPTS \
                    --add-opens java.base/sun.nio.ch=ALL-UNNAMED \
                    --add-opens java.base/java.io=ALL-UNNAMED"
                set -x
                mvn -B -C -ntp generate-resources
                """
            }
        }
        stage('Intermediate - Publish HTML for PDF rendering') {
            steps {
                script {
                    if (website_subdir as boolean) {
                        sh """
                        ssh ${websiteHost()} mkdir -p ${webHostDir}
                        rsync -aH target/output/ ${websiteHost()}:${webHostDir}/
                        """
                    } else {
                        sh "rsync -aEH target/output/ $HOME/var/website-content/resume/"
                    }
                }
            }
        }
        stage('wkhtmltopdf - html-to-PDF') {
            steps {
                script {
                    def pdfBaseOptions = '--page-height 333mm ' +
                            '--margin-bottom 0mm --margin-right 0mm --margin-left 0mm'
                    def zoomLevels = [
                            [zoom: '1.08', suffix: ''],
                            [zoom: '1.25', suffix: '-zoomed', pageWidth: '250mm'],
                    ]
                    def defaultPageWidth = '220mm'

                    for (zoom in zoomLevels) {
                        def pageWidth = zoom.pageWidth != null ? zoom.pageWidth : defaultPageWidth
                        sh """
                        set +x
                        for html_file in target/output/*.html
                        do
                            echo "Converting \$html_file to PDF with zoom ${zoom.zoom} ..."
                            wkhtmltopdf --zoom ${zoom.zoom} --page-width ${pageWidth} ${pdfBaseOptions} \
                            ${renderUrl}/\$(basename \$html_file) \
                            target/output/\$(basename \$html_file .html)${zoom.suffix}.pdf
                        done
                        set -x
                        """
                    }
                }
            }
        }
        stage('Publish - Web Host') {
            steps {
                sh "ssh ${websiteHost()} mkdir -p ${webHostDir}"
                sh "rsync -aH --delete-after target/output/ ${websiteHost()}:${webHostDir}/"
            }
        }
        stage('Publish - App server') {
            when {
                not {
                    expression {
                        website_subdir as boolean
                    }
                }
            }
            steps {
                sh "rsync -aEH --delete-after target/output/ $HOME/var/website-content/resume/"
            }
        }
    }
    post {
        always {
            junit testResults: '**/target/surefire-reports/*.xml,**/target/failsafe-reports/*.xml',
                    allowEmptyResults: true
            archiveArtifacts artifacts: '**/target/*.jar,**/target/*.war,**/target/*.ear,**/output/*',
                    allowEmptyArchive: true
        }
        success {
            script {
                if (website_subdir as boolean) {
                    def htmlFiles = sh(returnStdout: true, script: 'cd target/output && ls *.html').trim().split('\n')
                    for (htmlFile in htmlFiles) {
                        githubNotify description: 'Preview Changes Link',
                            context: "CI/deploy-preview/${htmlFile.replace('.html', '')}", status: 'SUCCESS',
                            targetUrl: "https://pullrequest.$targetUrlSuffix$website_subdir/resume/$htmlFile"
                    }
                }
            }
        }
    }
}
