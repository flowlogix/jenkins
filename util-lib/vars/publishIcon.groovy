// Uploads the icons/<name>.png library resource to releases/<name>/icon.png under downloadsDir on the hosting provider

void call(String name) {
    writeFile file: 'icon.png', text: libraryResource(resource: "icons/${name}.png", encoding: 'Base64'), encoding: 'Base64'
    sh """
    ssh ${websiteHost()} mkdir -p ${downloadsDir()}/releases/$name
    scp icon.png ${websiteHost()}:${downloadsDir()}/releases/$name/
    """
}
