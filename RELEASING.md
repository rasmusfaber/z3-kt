# Releasing

A release puts `xyz.faber:z3-kt` on Maven Central, through the Central Portal (central.sonatype.com) and the
`com.vanniktech.maven.publish` plugin in `build.gradle.kts`.

## Once

1. **Portal account.** Sign in at central.sonatype.com with Google, GitHub, or a username and password. The username
   cannot be changed later.
2. **Namespace.** In the Portal choose Add Namespace, enter `xyz.faber` and copy the Verification Key. Add a DNS TXT
   record on `faber.xyz` itself, not on a subdomain, with the key as its value. Press Verify only when
   `dig TXT faber.xyz +short` shows the record: a failed lookup is cached and delays the check.
3. **GPG key.** Central checks each file's signature against a public key on `keyserver.ubuntu.com`,
   `keys.openpgp.org` or `pgp.mit.edu`. Its documentation asks for a signature from the primary key and prescribes no
   algorithm or size; its own example is RSA 3072.

   ```bash
   gpg --full-generate-key                                          # RSA (sign only), 3072 bits or more
   gpg --list-secret-keys                                           # shows the fingerprint
   gpg --keyserver keyserver.ubuntu.com --send-keys <FINGERPRINT>
   ```

   The key's user ID, name and e-mail address, is public on the keyserver from then on and cannot be taken back.
   Before the first upload, check that the keyserver hands the key out, which can take a moment. This prints 200:

   ```bash
   curl -s -o /dev/null -w '%{http_code}\n' \
     'https://keyserver.ubuntu.com/pks/lookup?op=get&options=mr&search=0x<FINGERPRINT>'
   ```

4. **User token.** At central.sonatype.com/usertoken choose Generate User Token and give it a name and an expiry. The
   token is a username and a password, and it is shown once.
5. **Gradle properties**, in `~/.gradle/gradle.properties`, never in the repository:

   ```properties
   mavenCentralUsername=<token username>
   mavenCentralPassword=<token password>
   signAllPublications=true
   ```

   The signing key is not stored anywhere: the release command below passes it in two environment variables. With
   `signAllPublications=true` in place, `./gradlew publishToMavenLocal` asks for the key as well, and fails with
   `No configured signatory` without it. Add `-PsignAllPublications=false` to publish locally unsigned.

   With the token in place, any build that runs a `publish...ToMavenCentralRepository` task uploads a deployment to
   the Portal, `./gradlew publish` included; `publishToMavenLocal` is the task for local checks.

## Each release

1. Set `version` in `build.gradle.kts` and the version in the dependency line of the README's section "Getting the
   library", and commit. Those are the two places that name the version. A release version must not end in `-SNAPSHOT`:
   the same command would then publish to Central's snapshot repository instead.
2. Run `./gradlew check slowTest`.
3. Tag the commit with the bare version, without a `v` in front: `git tag <VERSION>`.
4. Upload:

   ```bash
   ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --export-secret-keys --armor <FINGERPRINT>)" \
     ./gradlew publishToMavenCentral -PmavenCentralAutomaticPublishing=false
   ```

   For a key with a passphrase, run this line first and `unset` the variable afterwards. It reads the passphrase
   without showing it, and `gpg` asks for it once more for the export:

   ```bash
   read -rs ORG_GRADLE_PROJECT_signingInMemoryKeyPassword && export ORG_GRADLE_PROJECT_signingInMemoryKeyPassword
   ```

   The command builds and signs the jar, the sources jar, the javadoc jar, the POM and the module file, and uploads
   them as one deployment. It ends right after the upload and prints the deployment id; Central validates the
   deployment afterwards, normally within a few minutes. Nothing is public yet. The zip that was uploaded stays in
   `build/publish/`.
5. At central.sonatype.com/publishing/deployments press Publish once the deployment shows VALIDATED, or Drop to
   discard it. If it shows FAILED, read the validation results, drop it, fix the cause and upload again. A failure
   with `Could not find a public key by the key fingerprint` means the keyserver did not hand out the key yet. The
   version has arrived when `https://repo1.maven.org/maven2/xyz/faber/z3-kt/<VERSION>/z3-kt-<VERSION>.pom` answers
   200.
6. Push the commit and the tag: `git push origin main <VERSION>`.

`./gradlew publishAndReleaseToMavenCentral` does steps 4 and 5 in one go, without the click: once validation passes,
the release can no longer be looked at or dropped.

## What cannot be undone

- A published version can be neither changed nor deleted. A mistake means a new version. Until Publish is pressed,
  the deployment can still be dropped.
- The coordinates `xyz.faber:z3-kt` stay on Maven Central for good.
- The Portal username.

Two things expire: the user token, on the date chosen for it, and the GPG key, which is then extended and sent to the
keyserver again. Central's free publishing currently has monthly limits, among them 7 releases; they are listed under
[Maven Central Publishing Limits](https://central.sonatype.org/publish/maven-central-publishing-limits/). One release
of this library is 20 files and about 1.3 MB.
