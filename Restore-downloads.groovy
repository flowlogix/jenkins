@Library('util') _l1

// Recreates the JStarter CLI's downloads on dl.flowlogix.com from its GitHub releases in flowlogix/apps,
// which hold the same files. Rebuilding them instead would change their checksums, which package managers pin.
// The APT and DNF repositories are those of the newest release, as they were signed and published.

def name = 'jstarter'         // the tool and its tags
def repository = 'apps'       // under flowlogix on GitHub

pipeline {
    agent any

    options {
        disableConcurrentBuilds()
        skipDefaultCheckout()
    }
    parameters {
        // Off by default, since the first build of a job runs with the defaults
        booleanParam(name: 'upload', defaultValue: false,
                description: 'Whether to upload the files to dl.flowlogix.com, or only check that they can be restored')
    }

    stages {
        stage('Download') {
            steps {
                deleteDir()
                script {
                    def releases = readJSON text: sh(returnStdout: true,
                            script: "curl -fsSL 'https://api.github.com/repos/flowlogix/$repository/releases?per_page=100'")
                    for (release in releases) {
                        if (release.tag_name.startsWith("$name-v")) {
                            def version = release.tag_name.substring("$name-v".length())
                            def archive = "$name-$version-linux-repositories.tar.gz"
                            def digests = ''
                            dir("releases/$version") {
                                for (asset in release.assets) {
                                    sh "curl -fsSL -o '${asset.name}' '${asset.browser_download_url}'"
                                    digests += "${asset.digest.substring('sha256:'.length())}  ${asset.name}\n"
                                }
                                writeFile file: 'digests', text: digests
                                sh 'shasum -a 256 -c digests checksums.txt'
                                // GitHub lists the newest release first
                                if (!fileExists('../../repositories') && fileExists(archive)) {
                                    sh "mkdir ../../repositories && tar -xzf $archive -C ../../repositories"
                                    sh 'cp *.deb ../../repositories/deb/ && cp *.rpm ../../repositories/rpm/'
                                }
                            }
                        }
                    }
                }
            }
        }
        stage('Upload') {
            when {
                expression { params.upload }
            }
            steps {
                // Without the @tmp directories that Jenkins creates for dir steps
                sh """
                ssh ${websiteHost()} mkdir -p ${downloadsDir()}/releases/$name
                rsync -a --exclude '*@tmp' --include '*/' --include '*.zip' --include '*.jar' --include checksums.txt --exclude '*' \
                    releases/ ${websiteHost()}:${downloadsDir()}/releases/$name/
                """
                uploadLinuxRepositories name, 'repositories'
                publishIcon name
            }
        }
    }

    post {
        cleanup {
            deleteDir()
        }
    }
}
