# Changelog

All notable changes to the vera[tag] OpenCms module are documented in this file. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

## [1.0.0] - 2026-12-07

Initial release of the vera[tag] module for OpenCms.

### Added

- **vera[tag]** Workplace app for root administrators with the General, Content, Synchronization and Settings pages.
- Pull synchronization every 45 minutes through an OpenCms scheduled job, plus manual runs.
- Optional authenticated push synchronization for content, configuration, placement, text-template and channel changes.
- Delivery filter that adds disclosures to published pages in the site-preferred or visitor-preferred language.
- Domain verification file and renderer scripts served from the website's own origin.
- Content overview with search, filters, sorting and disclosure issues.
- Module setup checks, and encrypted storage of the API key and push credential.

### Requirements and limitations

It requires OpenCms 22.0 (Jakarta EE) as the root web application, Java 21 or 25, a POSIX file system, HTTPS and a single OpenCms instance. It was verified on Java 25 with HTML files served from the VFS; template-rendered container pages and Java 21 have not been verified at runtime.
