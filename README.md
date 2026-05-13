# TFS Remake

![TFVC](https://img.shields.io/badge/TFVC-IntelliJ%20plugin-2f6fed)
![Java 11](https://img.shields.io/badge/Java-11-007396)
![IntelliJ IDEA](https://img.shields.io/badge/IntelliJ%20IDEA-2022.3-111827)
![Plugin ID](https://img.shields.io/badge/plugin%20id-TFS.Remake-16a34a)

TFS Remake is a maintained, source-owned remake of the legacy JetBrains Team Foundation Server / TFVC plugin for IntelliJ-based IDEs.

It keeps the familiar TFS workflow inside IntelliJ IDEA, then replaces fragile legacy pieces with REST-first Azure DevOps / TFS behavior where practical: history, diffs, annotations, labels, selected updates, rollback, Work Item reads, credential storage, and project-local explicit mappings.

TFS Remake is a TFVC plugin. It is not a Git migration layer.

## Highlights

- Keeps the familiar TFS menus, Local Changes, Repository, Show History, Annotate, comparisons, labels, rollback, and update actions.
- Uses REST-first Azure DevOps TFVC/WIT clients for migrated server management, history, content, annotation, labels, changesets, work-item queries, selected updates, and safe file-level check-in paths.
- Stores PAT, bearer, and Microsoft Entra SSO credentials through IntelliJ Password Safe when available.
- Adds explicit project-local mappings so a clean machine can understand which TFVC server path belongs to which local folder.
- Improves Repository and Show History: recent history loads first, older rows load on demand, and changed-file details are hydrated only when needed.
- Adds `Update File from TFS...` for a focused one-file update flow.
- Adds rollback options for applying a selected changeset inverse locally or creating a rollback changeset through REST.
- Adds safer refresh behavior with local state markers, `.tfignore` traversal, bounded paging/retry, throttled REST calls, and redacted diagnostics.
- Disables IntelliJ's standard Incoming view for this plugin; use Repository history and file-level update notifications instead.

## Compatibility

| Item | Value |
| --- | --- |
| Plugin ID | `TFS.Remake` |
| Plugin name | `TFS Remake` |
| Current version | `2026.0.1` |
| IntelliJ build range | `193.6911` to `223.*` |
| Practical target | IntelliJ IDEA `2022.3` |
| Java target | Java `11` |
| VCS | TFVC |

## What Changed Compared With The Old Plugin

- Repository opens with recent TFVC history and lazy-loads more rows as needed.
- Show History can show changed files for a selected revision and preview file diffs inline.
- Local Changes refresh repeats less work by using source-owned local state, verified baselines, cached mappings, and bounded local workers.
- Update Project can use known update state, changed paths, directory watermarks, bounded REST paging, parallel REST phases, and targeted refreshes.
- REST calls use capped batches, per-server throttling, retry backoff, and reusable clients.
- Saved credentials are moved out of plain `tfs.xml` storage where IntelliJ Password Safe is available.
- Explicit mappings make TFVC roots project-local and portable instead of relying only on old workstation cache discovery.
- Incoming is intentionally not supported by the standard IntelliJ Incoming tab.

## Installation

1. Download or build the plugin ZIP.
2. Open IntelliJ IDEA.
3. Go to `Settings -> Plugins`.
4. Choose `Install Plugin from Disk...`.
5. Select the plugin ZIP.
6. Restart the IDE.

## Setup

The plugin needs two pieces of configuration:

1. A server row with REST credentials.
2. A project-local explicit mapping that connects a TFVC server path to a local folder.

### 1. Choose Authentication

#### PAT / Basic-Compatible

1. In Azure DevOps, open your organization.
2. Go to user settings and create a Personal Access Token.
3. Choose the organization, expiration, and scopes required for your TFVC workflow.
4. In TFS Remake, choose `Basic/alternate-compatible`.
5. Fill `Username`.
6. Paste the token into `PAT`.
7. Keep credential storage enabled.

Azure DevOps shows a PAT only once. Store it safely.

#### Microsoft Entra SSO / MFA

1. In TFS Remake, choose `Microsoft Entra SSO`.
2. Keep the tenant as `organizations` or enter your tenant ID.
3. Enter the Entra client ID.
4. Click `Sign in with Microsoft...`.
5. Complete the browser/device-code flow.
6. Confirm that the dialog shows the signed-in identity.

This path uses Microsoft Entra tokens for REST calls. MFA and conditional access are handled by Microsoft's sign-in flow.

### 2. Add The Server Row

Open `TFS -> Edit Configuration...`, then add a server:

- `Server URI`: Azure DevOps organization URI or TFS collection URI.
- `Proxy URI`: leave empty unless this machine needs an HTTP proxy.
- `Authentication`: PAT/basic-compatible or Microsoft Entra SSO.

Saving a server row stores plugin configuration only. It does not create a TFVC workspace and does not run checkout/update.

### 3. Add The Explicit Mapping

Add a local mapping:

- `Server URI`: the same URI used by the server row.
- `Workspace name`: the real existing TFVC workspace name.
- `TFVC server path`: mapped server root, starting with `$/`.
- `Local path`: absolute local folder that matches that TFVC root.
- `Active mapping`: keep enabled.

The explicit mapping is project-local plugin data. It does not create, update, discover, or delete server workspaces.

### 4. Map The Directory In IntelliJ

Open `Settings -> Version Control -> Directory Mappings`.

Add the same local root and choose `TFS` as the VCS. IntelliJ still needs this IDE-level mapping to treat files as versioned.

## Common Workflows

### Repository

Open the Repository tool window to browse recent TFVC changesets. Older changesets load on demand. File lists and details load when a changeset is selected.

### Show History

Use Show History on a mapped file or folder to inspect revisions, changed files, and inline diffs.

### Update Project

Update Project tries to update mapped TFVC content using the plugin's REST/local-state path where available and falls back to compatibility behavior for unsupported flows.

### Update One File

Use `TFS -> Update File from TFS...` for a focused update of a selected mapped file.

### Rollback

Rollback can be applied locally for review or sent as a server rollback changeset through REST when the target changeset is supported.

## Current Limitations

TFS Remake does not claim full parity with every legacy TFS plugin feature.

Known limitations:

- Standard IntelliJ Incoming is disabled.
- Some legacy workspace management operations remain compatibility-bound.
- True local-version table mutation is not treated as a full replacement for Visual Studio / Team Explorer local workspace internals.
- Rename, branch, merge, lock, label mutation, and some policy flows can still depend on legacy or unsupported paths.
- Native/NTLM authentication modernization is not the main goal of this remake.
- This plugin does not turn TFVC into Git and does not provide a Git migration workflow.

## Build From Source

This source package is intentionally small:

- `src/main/java`: plugin implementation.
- `src/main/resources`: plugin metadata and resources.
- `src/test/java`: standalone test runners.
- `lib`: bundled third-party and generated SOAP/Axis dependencies used by the plugin.

Requirements:

- JDK 11 or newer.
- IntelliJ IDEA Community `2022.3.x` installation for IntelliJ Platform jars.
- The checked-in `lib` directory.

Build on Windows PowerShell:

```powershell
.\build.ps1 -IdeaHome "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2022.3.3"
```

Build on macOS/Linux:

```bash
./build.sh --idea-home "/Applications/IntelliJ IDEA CE_2022_3_3.app/Contents"
```

The resulting archive is:

```text
build\manual\tfs-remake.zip
```

Useful options:

```powershell
.\build.ps1 -SkipTests
.\build.ps1 -BuildDir "build\release"
```

```bash
./build.sh --skip-tests
./build.sh --build-dir "build/release"
```

## Run Static Test Runners

The tests are plain Java runner classes rather than a Gradle/JUnit project.

The build scripts compile test runners and run a small smoke-test set by default. To run a selected runner manually after a build:

```powershell
java -cp "build\manual\test-classes;build\manual\classes;$IDEA_HOME\lib\*;lib\*" `
  org.jetbrains.tfsIntegration.core.tfs.WorkstationSourceOwnedCacheTestRunner
```

```bash
java -cp "build/manual/test-classes:build/manual/classes:$IDEA_HOME/lib/*:lib/*" \
  org.jetbrains.tfsIntegration.core.tfs.WorkstationSourceOwnedCacheTestRunner
```

Live QA runners are disabled by default and require explicit environment variables. Do not commit PATs, bearer tokens, server URLs, or local workstation paths.

## Troubleshooting

### `Team Foundation Server mappings not found`

Check both places:

- `TFS -> Edit Configuration...`: server row and explicit mapping exist and are active.
- `Settings -> Version Control -> Directory Mappings`: local root is mapped to `TFS`.

### `401 Unauthorized`

Authentication failed. Re-enter the PAT or sign in again with Microsoft Entra.

### `403 Forbidden`

The account reached the server but does not have the required permissions for the organization, project, collection, or TFVC path.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
