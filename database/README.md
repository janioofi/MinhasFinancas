# PostgreSQL direct connection setup

`bootstrap_roles_and_schemas.sql` provisions the example `janio` and `mariana`
login roles and their private schemas in an existing, dedicated
`minhas_financas` database. Run it as a database administrator using `psql`;
the final `\password` commands prompt for passwords rather than storing them in
the script or shell history. It is intentionally not idempotent and should be
reviewed before running against a database containing existing objects.

The script creates the `categories` and `expenses` tables the app expects
inside each user's schema. Do not run this against a database that already has
objects or roles with these names without reviewing the statements.
New expense tables include payment-method and installment fields. For schemas
created before that change, run `database/migrations/003_expense_payment_methods.sql`
once in each account schema before synchronizing the updated app.

For the existing Railway database named `railway`, use
`bootstrap_railway_roles_and_schemas.sql` instead. It creates only the two
private schemas, limited login roles, and the app tables; it deliberately does
not revoke permissions on the existing database or `public` schema. Connect
to the Railway public endpoint (`ballast.proxy.rlwy.net:49044`, database
`railway`) as the administrator after rotating any exposed admin password:

```text
psql -h ballast.proxy.rlwy.net -p 49044 -U postgres -d railway -W
\i database/bootstrap_railway_roles_and_schemas.sql
```

The script uses `\password` prompts for the two app roles. Do not put database
passwords in source files, command arguments, or the Android app.

## Connecting from Android

The app's fixed connection values are the Railway public endpoint:
`ballast.proxy.rlwy.net`, port `49044`, database `railway`. On first launch,
enter only the individual login (`janio` or `mariana`) and that role's password;
the app uses the login as its schema name, validates the connection, and imports
remote rows in batches of 250. Credentials are encrypted with an AES-GCM key
held by Android Keystore and persist across app launches. Android's **Clear
cache** does not remove app settings; use **Clear storage/data** or uninstall
to remove them. The internal Railway hostname
(`postgres.railway.internal`) is not reachable from an Android phone outside
Railway. The app requires PostgreSQL TLS with certificate and host verification
(`sslmode=verify-full`), verifies the authenticated role/schema, writes locally
to Room first, then uses the manual **Synchronize now** action to push pending
rows and pull remote rows. Schema, role and tables must already exist; the app
does not create database objects or elevate permissions.

The Android build pins PostgreSQL JDBC 42.2.5 because newer pgjdbc versions
reference JVM management APIs unavailable on Android. Railway's PostgreSQL
template uses a private CA, so the app pins the verified Railway root CA and
retains pgjdbc `verify-full` hostname verification. The CA is public, but must
be re-verified and updated if Railway rotates it. This older driver and direct
database access are compatibility workarounds, not a recommended long-term
production configuration. Prefer an HTTPS API for a durable deployment.

## Important security and operational consequences

Direct client-to-database access is a deliberate exception to the preferred
API architecture. It requires the PostgreSQL endpoint to be reachable from
phones, expands the exposed attack surface, and requires distributing a
database password to each user/device. The app does not persist the password
or provide background sync; users must re-enter it for a test or sync. Use
only individual `NOSUPERUSER`, `NOCREATEDB`, `NOCREATEROLE`, `NOINHERIT`
accounts with no cross-schema grants. Never use an administrator account.
Restrict inbound network access to trusted sources where possible, enforce
TLS with a publicly trusted or correctly installed CA certificate, and back
up the database. If hosting does not permit direct PostgreSQL access or the
risks are unacceptable, an HTTPS API remains necessary.

The app does not yet provide account registration, password reset, scheduled
background sync, or conflict-resolution UI. Concurrent edits based on an old
version are rejected rather than silently overwritten.
