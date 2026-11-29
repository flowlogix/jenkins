// Uploads the signed APT and DNF repositories in <dir>/deb and <dir>/rpm, and the signing key,
// to releases/ under downloadsDir on the hosting provider

void call(String name, String dir = 'dist') {
    String host = websiteHost()
    String releases = "${downloadsDir()}/releases"

    // Packages go up before the indexes that list them, so an index never points at a missing file.
    // repodata/ is replaced whole, since createrepo_c names its files after their checksums.
    sh """
    ssh $host mkdir -p $releases/$name/apt $releases/$name/dnf
    scp $dir/flowlogix.asc $host:$releases/
    scp $dir/deb/*.deb $host:$releases/$name/apt/
    scp $dir/deb/Packages $dir/deb/Packages.gz $dir/deb/Release $dir/deb/InRelease $dir/deb/Release.gpg \
        $host:$releases/$name/apt/
    scp $dir/rpm/*.rpm $dir/rpm/${name}.repo $host:$releases/$name/dnf/
    rsync -a --delete $dir/rpm/repodata/ $host:$releases/$name/dnf/repodata/
    """
}
