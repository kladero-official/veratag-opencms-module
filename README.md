<div align="center">
  <a href="https://vera-tag.com">
    <img src="docs/images/vera-tag-wordmark.svg" alt="vera[tag]" width="250">
  </a>

  <h1>AI content disclosures, seamlessly connected to OpenCms.</h1>

  <p>
    The official <strong>vera[tag] OpenCms module</strong> by <strong>Kladero GmbH</strong>.<br>
    Synchronize disclosure data from vera[tag], manage your integration in the OpenCms Workplace,
    and deliver language-aware AI content disclosures to website visitors.
  </p>

  <p>
    <a href="https://vera-tag.com"><strong>Explore vera[tag]</strong></a>
    &nbsp;·&nbsp;
    <a href="#getting-started"><strong>Get started</strong></a>
    &nbsp;·&nbsp;
    <a href="#build-from-source"><strong>Build from source</strong></a>
    &nbsp;·&nbsp;
    <a href="#how-it-works"><strong>How it works</strong></a>
  </p>

  <p>
    <img alt="Release 1.0.0" src="https://img.shields.io/badge/release-1.0.0-0066FF?style=flat-square">
    <img alt="OpenCms 22.0" src="https://img.shields.io/badge/OpenCms-22.0-B31B1B?style=flat-square">
    <img alt="Java 21 or 25" src="https://img.shields.io/badge/Java-21%20%7C%2025-ED8B00?style=flat-square&logo=openjdk&logoColor=white">
    <img alt="License GPL version 2 or later" src="https://img.shields.io/badge/license-GPLv2%2B-002255?style=flat-square">
    <img alt="Source available" src="https://img.shields.io/badge/source-available-10B981?style=flat-square">
  </p>
</div>

![vera[tag] OpenCms module — product overview](docs/images/veratag-opencms-banner.png)

> **Disclosure data belongs in one place.** Manage your AI content disclosures in the vera[tag] platform; let the OpenCms module take care of synchronization and delivery on your website.

---

## At a glance

| Capability | Description |
| :-- | :-- |
| **Centralized disclosure management** | Connect an OpenCms website to its corresponding vera[tag] channel. |
| **Automatic synchronization** | Fetch current disclosure data every 45 minutes with an OpenCms scheduled job. |
| **Optional push updates** | Receive authenticated changes from vera[tag] without waiting for the next scheduled pull. |
| **Language-aware delivery** | Use the website's language or visitors' preferred languages, according to the configured mode and available disclosure translations. |
| **Content visibility** | Search, filter and sort synchronized content and review disclosure-related issues. |
| **Integrated administration** | Manage connection settings, verification, synchronization and disclosure status in a Workplace app for root administrators. |

### Explore the admin experience

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="docs/images/opencms-general.png" alt="vera[tag] General page showing the channel and connection overview" width="100%"><br>
      <strong>01 — General</strong><br>
      <sub>Connection overview, channel information, and synchronization status.</sub>
    </td>
    <td width="50%" valign="top">
      <img src="docs/images/opencms-content.png" alt="vera[tag] Content page with synchronized content and disclosure information" width="100%"><br>
      <strong>02 — Content</strong><br>
      <sub>Content overview, disclosure status, and render-script information.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <img src="docs/images/opencms-synchronization.png" alt="vera[tag] Synchronization page showing pull and push activity" width="100%"><br>
      <strong>03 — Synchronization</strong><br>
      <sub>Latest pull and push activity, with status and diagnostics.</sub>
    </td>
    <td width="50%" valign="top">
      <img src="docs/images/opencms-settings.png" alt="vera[tag] Settings page with integration configuration" width="100%"><br>
      <strong>04 — Settings</strong><br>
      <sub>API connection, domain verification, optional push, language preferences, and module setup status.</sub>
    </td>
  </tr>
</table>

---

## Getting started

### Requirements

| For an OpenCms installation | Requirement |
| :-- | :-- |
| **OpenCms** | **22.0** (Jakarta EE), deployed as the **root web application** |
| **Java** | **21** or **25** |
| **Server** | Linux (or another POSIX file system), HTTPS, one public website address, and access to the server environment and `web.xml` |
| **Instances** | **One** OpenCms instance. Clustered setups are not supported. |
| **vera[tag]** | A vera[tag] account, an OpenCms-enabled channel, and an API key |

> **Note:** The server needs neither Node.js nor Maven. They are only involved if you build the module from this source repository. The module keeps its data in its own embedded database, so it adds no tables to the OpenCms database.

### 1. Prepare the server (one-time)

The module cannot change the server environment itself. Create a private directory and an encryption key **outside the web application**, owned by the account that runs the servlet container (here `jetty`):

```sh
install -d -m 0700 -o jetty -g jetty /var/lib/veratag /var/lib/veratag/data
head -c 32 /dev/urandom > /var/lib/veratag/module.key
chown jetty:jetty /var/lib/veratag/module.key
chmod 600 /var/lib/veratag/module.key
```

Then set these variables in the environment of the servlet container:

| Variable | Value |
| :-- | :-- |
| `VERATAG_DATA_DIR` | `/var/lib/veratag/data` (mode `0700`, persistent) |
| `VERATAG_KEY_FILE` | `/var/lib/veratag/module.key` (exactly 32 random bytes, owner access only) |
| `VERATAG_SITE_URL` | The public address of the website, for example `https://www.example.org` |
| `VERATAG_INGRESS_CONFIRMED_AT` | Set **after** the checks in step 4, for example `2026-12-07T09:00:00Z` |

Keep the key. Without it, saved credentials cannot be read. Never commit it.

### 2. Install the module

1. Download `veratag-opencms-module-<version>.zip` from the [GitHub releases page](https://github.com/kladero-official/veratag-opencms-module/releases), or [build it yourself](#build-from-source).
2. Import the ZIP with the **Modules** app of the Workplace (or `importModule` in the OpenCms shell).
3. Add the delivery filter to `WEB-INF/web.xml`, **before the other filter mappings**:

   ```xml
   <filter>
     <filter-name>VeraTagDeliveryFilter</filter-name>
     <filter-class>com.kladero.veratag.opencms.host.DeliveryFilter</filter-class>
   </filter>
   <filter-mapping>
     <filter-name>VeraTagDeliveryFilter</filter-name>
     <url-pattern>/*</url-pattern>
     <dispatcher>REQUEST</dispatcher>
   </filter-mapping>
   ```

4. Restart the servlet container.

### 3. Check reverse proxies

The module compares each request with `VERATAG_SITE_URL`, so the servlet container must report the public scheme, host and port. Behind a TLS-terminating proxy, enable forwarded-header support (in Jetty: `--modules=http-forwarded`). The proxy must also pass the `Authorization` header through, which push synchronization needs.

### 4. Finish module setup

1. Log in as a root administrator and open the **vera[tag]** app in the Workplace.
2. Go to **Settings → Module setup** and select **Check module setup**. This registers the scheduled job (it runs every minute and starts the work that is due). No system cron is needed.
3. Confirm from outside the server that a published page, `/.well-known/…` and `/veratag/v1/…` reach this installation. Then set `VERATAG_INGRESS_CONFIRMED_AT` to the time of that check and restart.

> **Saving connection settings stays blocked until module setup shows Ready**, including the confirmation in point 3.

### 5. Connect your vera[tag] channel

1. Follow the connection instructions in the [vera[tag] platform](https://vera-tag.com) to verify your domain. Enter the verification token under **Settings**; the module then serves `/.well-known/veratag-verify-{token}.txt`.
2. Obtain the API key of your channel and save it under **Settings**. Saving the key starts the first pull synchronization.
3. Check **General** or **Synchronization** to confirm that it succeeded.

### 6. Choose your synchronization setup

**Pull synchronization is the standard connection mechanism.** It runs when you save the API key, when you start it manually, and every 45 minutes through the scheduled job.

For more immediate updates, you can **optionally configure push synchronization** in Settings. The platform then sends authenticated updates to `POST /veratag/v1/push-api/receive`, which must be reachable from the internet.

### 7. Configure disclosure language

Under **Settings → Visitor Disclosure Language**, choose how the module selects the disclosure language:

- **Site-preferred:** Use the language of the OpenCms request.
- **Visitor-preferred:** Consider the visitor's preferred browser language and the configured fallback.

A disclosure is served in a language only when its disclosure configuration contains the necessary texts. HTML files served directly from the VFS have no request locale of their own; for them OpenCms' default locale is used.

### 8. Review the result

Open a published page **in a private browser window**. Disclosures are added to published (Online) content only: while you are logged in to the Workplace, OpenCms usually shows you the Offline project, without disclosures.

![Example of a vera[tag] disclosure displayed on an OpenCms site](docs/images/opencms-frontend.png)

---

## How it works

```mermaid
flowchart TD
    A["vera[tag] platform<br/>Channel & disclosure configuration"]
    B["Scheduled pull<br/>OpenCms → vera[tag]"]
    C["Optional authenticated push<br/>vera[tag] → OpenCms"]
    D["OpenCms module<br/>Private disclosure storage"]
    E["Page request<br/>Match content & language"]
    F["Frontend renderer<br/>Visitor-facing disclosures"]

    A --> B
    A --> C
    B --> D
    C --> D
    D --> E
    E --> F

    classDef platform fill:#002255,color:#fff,stroke:#002255;
    classDef process fill:#F0F6FF,color:#002255,stroke:#99C2FF;
    classDef output fill:#0066FF,color:#fff,stroke:#0066FF;
    class A platform;
    class B,C,D,E process;
    class F output;
```

1. **Connect** — A root administrator configures domain verification and the channel API key.
2. **Synchronize** — The scheduled job pulls disclosure data; an optional authenticated push endpoint accepts changes from the platform.
3. **Store** — The module keeps disclosures, history and encrypted credentials in `VERATAG_DATA_DIR`.
4. **Resolve** — A servlet filter matches the requested page and picks the language according to the configured mode.
5. **Render** — The module adds the disclosure data and the renderer script, served from your own origin, to the page.

---

## Built for transparency

This repository contains the **Java implementation**, the **React/TypeScript admin UI source** and a **public release build** with pinned toolchain images.

| What you can inspect | Where |
| :-- | :-- |
| Workplace app, admin API, delivery filter and setup checks | [`src/java/com/kladero/veratag/opencms/host/`](src/java/com/kladero/veratag/opencms/host/) |
| Synchronization, push, reset and renderer services | [`src/java/com/kladero/veratag/opencms/sync/`](src/java/com/kladero/veratag/opencms/sync/) |
| Page matching, language selection and HTML delivery | [`src/java/com/kladero/veratag/opencms/serving/`](src/java/com/kladero/veratag/opencms/serving/) |
| Communication with the vera[tag] backend | [`src/java/com/kladero/veratag/opencms/http/`](src/java/com/kladero/veratag/opencms/http/) |
| Persistence and database schema | [`src/java/com/kladero/veratag/opencms/persistence/`](src/java/com/kladero/veratag/opencms/persistence/) · [`src/resources/`](src/resources/) |
| Secret handling | [`src/java/com/kladero/veratag/opencms/storage/`](src/java/com/kladero/veratag/opencms/storage/) |
| React admin UI and styles | [`src/ui/admin/`](src/ui/admin/) |
| Public release build | [`scripts/`](scripts/) |
| Third-party components and licenses | [`THIRD_PARTY_NOTICES.txt`](THIRD_PARTY_NOTICES.txt) |

### Security and service boundaries

- The module talks to the vera[tag] backend over **HTTPS** only, at an address fixed at build time.
- The API key and the push credential are **encrypted at rest** (AES-256-GCM) with your key file.
- The admin API requires a root administrator, a same-origin request and a session-bound token.
- The push receiver checks its own bearer credential and can be switched off.
- An active connection requires the external vera[tag] service. This is **not** a standalone disclosure-management platform.

### Known limitations

- Verified on the official OpenCms 22.0 Docker image (Jetty 12, Java 25) with HTML files served from the VFS. Template-rendered container pages, other servlet containers and Java 21 have not been verified at runtime.
- Static export that is served without passing through the delivery filter receives no disclosures.
- One public website address per installation.

> **Handling credentials:** Never put real API keys, push secrets, verification tokens, or personal information in screenshots, GitHub issues, pull requests, or example configuration files.

---

## Build from source

### Prerequisites

- **Node.js 22.13 or newer**
- **Docker** with BuildKit (the default in current versions)
- An internet connection: the build pulls pinned images (including OpenCms) and the locked npm and Maven dependencies

Java, Maven and the OpenCms libraries do **not** need to be installed. The build runs inside containers.

### Build command

```sh
npm run zip:release
```

**Output**

```text
dist/
└── veratag-opencms-module-<version>.zip
```

[`scripts/Dockerfile`](scripts/Dockerfile) compiles the admin UI with Node.js and the library with Maven against the libraries of the official OpenCms image. [`scripts/build-zip-release.mjs`](scripts/build-zip-release.mjs) then assembles the module ZIP.

<details>
<summary><strong>What's inside the generated ZIP?</strong></summary>

```text
manifest.xml                                   # OpenCms module manifest
system/modules/com.kladero.veratag.opencms/
├── admin/                                     # Workplace app entry points (JSP)
├── lib/veratag-module.jar                     # Module library, exported to WEB-INF/lib
├── resources/                                 # Compiled admin UI, icons, flags, fonts
├── LICENSE
├── TRADEMARKS.md
└── THIRD_PARTY_NOTICES.txt
```

</details>

<details>
<summary><strong>How reproducible is the release build?</strong></summary>

The images are pinned by digest (`scripts/image-lock.json`), npm dependencies by `package-lock.json`, and the JAR and ZIP use fixed timestamps. The release ZIP was verified to be byte-identical to a rebuild from this source.

</details>

---

## Updating and uninstalling

**Update:** back up `VERATAG_DATA_DIR` and the key file, replace the module with the new ZIP in the Modules app, and restart the servlet container.

**Uninstall:** disconnect the channel under **Settings**, delete the scheduled job **vera[tag] synchronization**, remove the filter from `web.xml`, delete the module and restart. The data directory and key file stay until you delete them.

---

## FAQ

<details>
<summary><strong>Is a vera[tag] account required?</strong></summary>

Yes. The module connects an OpenCms website to a channel on the external vera[tag] platform.

</details>

<details>
<summary><strong>Do I need to enable push synchronization?</strong></summary>

No. Pull synchronization works on its own.

</details>

<details>
<summary><strong>Why can't I save the API key?</strong></summary>

Module setup is not Ready yet. Open <strong>Settings → Module setup</strong>; the rows that need attention say what is missing.

</details>

<details>
<summary><strong>Why don't I see disclosures on my page?</strong></summary>

Open it in a private window to see the published version. Check that the page is listed under <strong>Content</strong> as disclosed, with exactly the same address.

</details>

<details>
<summary><strong>The module stopped working after a container restart. Why?</strong></summary>

The key file and data directory must stay owner-only. Some platforms add group access to mounted volumes (for example Kubernetes with <code>fsGroup</code>). Restore modes <code>0600</code> and <code>0700</code> before the servlet container starts.

</details>

---

## Contributing and reporting issues

Please [open an issue](https://github.com/kladero-official/veratag-opencms-module/issues) for bug reports. Include your OpenCms and Java versions, the module version, the affected page or feature and steps to reproduce. **Redact all credentials and personal data.** Release notes are in the [changelog](docs/CHANGELOG.md).

**Security issues:** Please report suspected vulnerabilities privately to Kladero GmbH through the [official company website](https://kladero.com), rather than publicly disclosing exploit details in an issue.

## Licensing and trademarks

The module is published under the **GNU General Public License, version 2 or later**. See [`LICENSE`](LICENSE).

- [`THIRD_PARTY_NOTICES.txt`](THIRD_PARTY_NOTICES.txt) lists third-party components and their licenses.
- [`TRADEMARKS.md`](TRADEMARKS.md) explains the trademark and branding status of **vera[tag]** and **Kladero**.
- The module integrates with the separately operated vera[tag] service, which is not part of this repository.

---

<div align="center">
  <img src="docs/images/vera-tag-wordmark.svg" alt="vera[tag]" width="155">
  <p><strong>Content transparency, connected.</strong></p>
  <p>
    Developed and maintained by <a href="https://kladero.com"><strong>Kladero GmbH</strong></a>.<br>
    <a href="https://vera-tag.com">vera-tag.com</a>
  </p>
</div>
