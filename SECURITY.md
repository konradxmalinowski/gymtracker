# Security

## Supported versions

Only the [latest release](https://github.com/konradxmalinowski/gymtracker/releases/latest) gets fixes.

## Reporting a problem

Please do not open a public issue. Use the [private report form](https://github.com/konradxmalinowski/gymtracker/security/advisories/new) and include the app version, the Android version, the steps and what an attacker could gain.

This is a hobby project run by one person, so there is no guaranteed response time.

## What matters most here

- Workout data, measurements and photos stay on the phone. Anything that lets another app or a server read them is a security problem.
- The app goes online only to read the latest GitHub release and to download it. It checks the file against the SHA-256 that GitHub reports, and Android accepts an update only if it is signed with the same key.
- Backup and plan files come from outside the app. A file that crashes the app or damages existing data during import is worth reporting.
