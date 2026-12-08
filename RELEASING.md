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
   `keys.openpgp.org` or `pgp.mit.edu`. The signature must come from the primary key, because signing subkeys are not
   supported. Central prescribes no algorithm and its own example is RSA 3072, so RSA is the safe choice.

   ```bash
   gpg --full-generate-key                                          # RSA (sign only), 3072 bits or more, with a passphrase
   gpg --list-secret-keys                                           # shows the fingerprint
   gpg --keyserver keyserver.ubuntu.com --send-keys <FINGERPRINT>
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
   library", and commit. Those are the two places that name the version. A release version cannot end in `-SNAPSHOT`.
2. Run `./gradlew check slowTest`.
3. Tag the commit with the bare version, without a `v` in front: `git tag <VERSION>`.
4. Upload:

   ```bash
   read -rs ORG_GRADLE_PROJECT_signingInMemoryKeyPassword && export ORG_GRADLE_PROJECT_signingInMemoryKeyPassword
   ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --export-secret-keys --armor <FINGERPRINT>)" ./gradlew publishToMavenCentral
   ```

   The first line reads the key's passphrase without showing it, and `gpg` asks for it once more for the export. The
   command builds and signs the jar, the sources jar, the javadoc jar, the POM and the module file, and uploads them
   as one deployment, which Central validates. Nothing is public yet.
5. At central.sonatype.com/publishing/deployments press Publish on the validated deployment, or Drop to discard it.
   The plugin's documentation says it can take 10 to 30 minutes until the version is on Maven Central.
6. Push the commit and the tag: `git push origin main <VERSION>`.

`./gradlew publishAndReleaseToMavenCentral` does steps 4 and 5 in one go, without the click.

## What cannot be undone

- A published version can be neither changed nor deleted. A mistake means a new version. Until Publish is pressed,
  the deployment can still be dropped.
- The coordinates `xyz.faber:z3-kt` stay on Maven Central for good.
- The Portal username.

Two things expire: the user token, on the date chosen for it, and the GPG key, which is then extended and sent to the
keyserver again. Central's free publishing currently has monthly limits, among them 7 releases; they are listed under
[Maven Central Publishing Limits](https://central.sonatype.org/publish/maven-central-publishing-limits/). One release
of this library is 20 files and about 1.3 MB.
