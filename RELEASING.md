# Releasing

A release puts `xyz.faber:z3-kt` on Maven Central, through the Central Portal (central.sonatype.com) and the
`com.vanniktech.maven.publish` plugin in `build.gradle.kts`.

There are two ways to make one: from GitHub, where publishing a GitHub Release starts
`.github/workflows/release.yml`, and by hand from a clone. Both run the same Gradle task and end in the same kind of
deployment on the Portal. Steps 1 to 4 under Once serve both.

No file in the repository names the version of a release. The build takes it from the Gradle property `version`: the
release workflow passes the tag of the GitHub Release there, and a release by hand passes `-Pversion`. Every other
build has the placeholder `0.0.0-SNAPSHOT` from `gradle.properties`, which `build.gradle.kts` refuses to upload.
`build.gradle.kts` must not assign `version` itself: an assignment there wins over the property, and the build then
refuses to upload. The README shows the newest version through a badge that reads Maven Central.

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
   token is a username and a password, and it is shown once. A token cannot be limited to a namespace: whoever holds
   it can publish under every namespace of the account. Give GitHub a token of its own, so that it can be revoked
   alone.
5. **Gradle properties**, for releasing by hand, in `~/.gradle/gradle.properties`, never in the repository:

   ```properties
   mavenCentralUsername=<token username>
   mavenCentralPassword=<token password>
   signAllPublications=true
   ```

   The signing key is not stored in this file: the release command below passes it in an environment variable.

   `./gradlew publishToMavenLocal` is the task for local checks. It publishes the placeholder version and needs no
   key: the plugin asks for no signature on a `-SNAPSHOT`. With `-Pversion=<VERSION>` and `signAllPublications=true`
   in place it asks for the key, and fails with `No configured signatory` without it; add
   `-PsignAllPublications=false` to publish that locally unsigned.

   With the token in place, a build with `-Pversion=<VERSION>` that runs a `publish...ToMavenCentralRepository` task
   uploads a deployment to the Portal, `./gradlew publish -Pversion=<VERSION>` included. Without `-Pversion` such a
   task stops before it uploads, with `'0.0.0-SNAPSHOT' is not a release version`.
6. **GitHub environment and secrets**, for releasing from GitHub. The workflow's upload job runs in the environment
   `maven-central` and reads three secrets from it. Create the environment before the workflow file is on main: a job
   that names an environment which does not exist makes GitHub create it, unprotected. You are its required reviewer,
   and tags are the only refs that may use it:

   ```bash
   printf '{"prevent_self_review": false, "can_admins_bypass": false, "reviewers": [{"type": "User", "id": %s}],
     "deployment_branch_policy": {"protected_branches": false, "custom_branch_policies": true}}' \
     "$(gh api user --jq .id)" | gh api --method PUT 'repos/{owner}/{repo}/environments/maven-central' --input -
   gh api --method POST 'repos/{owner}/{repo}/environments/maven-central/deployment-branch-policies' \
     -f name='*' -f type=tag
   ```

   In the browser this is Settings, Environments, New environment: Required reviewers with yourself, Prevent
   self-review and Allow administrators to bypass configured protection rules both unticked, and under Deployment
   branches and tags choose Selected branches and tags and add a rule of type Tag with the pattern `*`.

   Then the secrets, as secrets of that environment and not of the repository. `gh` reads each value from standard
   input, so that it is in no command line and no shell history; without a pipe it asks at a prompt that does not echo:

   ```bash
   gh secret set MAVEN_CENTRAL_USERNAME --env maven-central     # paste the token's username
   gh secret set MAVEN_CENTRAL_PASSWORD --env maven-central     # paste the token's password
   gpg --export-secret-keys --armor <FINGERPRINT> | gh secret set SIGNING_IN_MEMORY_KEY --env maven-central
   gh secret list --env maven-central                           # three names, never values
   ```

   The workflow passes no passphrase, so the key in `SIGNING_IN_MEMORY_KEY` must be one without a passphrase. A
   protected key fails in the upload job with `checksum mismatch in checksum of 20 bytes`.

   A job can read these secrets only if it names the environment, and only after you have approved that run. That
   approval is what protects them. The checks before it only catch mistakes: the run uses the workflow file of the
   tagged commit, so a commit that changes that file changes the checks too. Approve only a run that you started
   yourself. The approval can also be given through GitHub's API by anything that holds a token of yours with the
   `repo` scope, and such a token can change the environment's rules as well: the secrets are as safe as your GitHub
   account and its tokens.

## Each release, from GitHub

1. Publish a GitHub Release with the version as its tag, on main: Releases, Draft a new release, or

   ```bash
   gh release create <VERSION> --target main --title <VERSION> --generate-notes
   ```

   The tag is the version, and it is typed here and nowhere else. It is three numbers, without a `v` in front and
   without `-SNAPSHOT`, and it is the next patch, minor or major version after the highest one on Maven Central: after
   0.1.0 that is 0.1.1, 0.2.0 or 1.0.0. A patch release for an older line, 0.2.1 once 0.3.0 exists, does not pass
   that check: release it by hand, from that line's branch and by the RELEASING.md of that branch. Do not make the
   tag locally first; GitHub creates it, on its own main and not on your clone's: push first. The Release is public
   at once, some time before the version can be downloaded from Maven Central.
2. The run "Release" under Actions checks the tag against those rules, that the commit is on main and has something
   the last release does not, that the build takes the tag as its version and that the version is not on Maven
   Central yet, and runs `./gradlew check slowTest`. If it fails, nothing has been uploaded. After a network error
   (Gradle could not download something, Maven Central or GitHub did not answer) press Re-run failed jobs: it uses
   the same commit and tag. Do the same a few minutes later if the run names a version as the last one that is not
   the newest: Maven Central lists a version some minutes after it can be downloaded. Otherwise delete the Release
   and the tag, fix the cause and start again.

   ```bash
   gh release delete <VERSION> --cleanup-tag --yes
   ```

3. When the checks have passed, the run waits for you. Open it, press Review deployments, tick `maven-central` and
   press Approve and deploy; to stop instead, press Reject there. Do not leave a run waiting: the next release run
   waits behind it. The job signs and uploads; its summary shows the deployment id. A green job means uploaded, not
   validated and not published.

   If the job fails, look at central.sonatype.com/publishing/deployments first. If no deployment is there, nothing
   was uploaded: fix the cause (for an expired token, generate a new one and set the two secrets again) and press
   Re-run failed jobs. Running the job again after it has uploaded makes a second deployment of the same version:
   drop the one you do not publish.
4. The workflow has one switch, `ORG_GRADLE_PROJECT_mavenCentralAutomaticPublishing`. While it says `'false'`, the
   deployment waits on the Portal: do step 4 of the route by hand, which is then the last step. To upload again after
   a FAILED deployment, re-run the run if the cause was outside the commit, and otherwise delete the Release and the
   tag as in step 2. With `'true'` Central publishes the deployment as soon as it has validated it, the release can no
   longer be looked at or dropped, and the job fails with Central's messages if validation fails.

## Each release, by hand

1. Run `./gradlew check slowTest`.
2. Tag the commit with the version: `git tag <VERSION>`. A release version is three numbers, without a `v` in front
   and without `-SNAPSHOT`; `build.gradle.kts` refuses to upload anything else.
3. Upload. The command reads the version from the tag of step 2, so that it is typed once:

   ```bash
   ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --export-secret-keys --armor <FINGERPRINT>)" \
     ./gradlew publishToMavenCentral -Pversion="$(git tag --points-at HEAD)" \
     -PmavenCentralAutomaticPublishing=false
   ```

   On a commit without a tag, or with more than one, the build stops before it uploads; with more than one, pass
   `-Pversion=<VERSION>` yourself.

   For a key with a passphrase, run this line first and `unset` the variable afterwards. It reads the passphrase
   without showing it, and `gpg` asks for it once more for the export:

   ```bash
   read -rs ORG_GRADLE_PROJECT_signingInMemoryKeyPassword && export ORG_GRADLE_PROJECT_signingInMemoryKeyPassword
   ```

   The command builds and signs the jar, the sources jar, the javadoc jar, the POM and the module file, and uploads
   them as one deployment. It ends right after the upload and prints the deployment id; Central validates the
   deployment afterwards, normally within a few minutes. Nothing is public yet. The zip that was uploaded stays in
   `build/publish/`.
4. At central.sonatype.com/publishing/deployments press Publish once the deployment shows VALIDATED, or Drop to
   discard it. If it shows FAILED, read the validation results, drop it, fix the cause and upload again. A failure
   with `Could not find a public key by the key fingerprint` means the keyserver did not hand out the key yet. The
   version has arrived when `https://repo1.maven.org/maven2/xyz/faber/z3-kt/<VERSION>/z3-kt-<VERSION>.pom` answers
   200.
5. Push the commit and the tag: `git push origin main <VERSION>`. Pushing the tag starts no workflow. Publishing a
   GitHub Release for the version does start the release workflow: do that only when the version answers 200, and
   expect that run to stop at one of its checks. If it gets as far as asking for approval, reject it (Review
   deployments, Reject). A Release for a tag whose commit is older than the workflow file, such as 0.1.0, starts
   nothing.

`./gradlew publishAndReleaseToMavenCentral -Pversion=<VERSION>` does steps 3 and 4 in one go, without the click: once
validation passes, the release can no longer be looked at or dropped. The workflow's switch set to `'true'` is the
same thing.

## What cannot be undone

- A published version can be neither changed nor deleted. A mistake means a new version. Until Publish is pressed,
  the deployment can still be dropped.
- The coordinates `xyz.faber:z3-kt` stay on Maven Central for good.
- The Portal username.

A GitHub Release and its tag can be deleted and made again, as long as the version has not been published on Maven
Central and immutable releases are switched off for the repository. With them switched on, the tag name of a deleted
Release cannot be used again.

Two things can expire: the user token, on the date chosen for it, and the GPG key, if it was given an expiry date; it
is then extended and sent to the keyserver again. A new token replaces the old one where that was stored: in
`~/.gradle/gradle.properties`, or in the two secrets of the environment.
Central's free publishing currently has monthly limits, among them 7 releases; they are listed under
[Maven Central Publishing Limits](https://central.sonatype.org/publish/maven-central-publishing-limits/). One release
of this library is 20 files and about 1.3 MB.
