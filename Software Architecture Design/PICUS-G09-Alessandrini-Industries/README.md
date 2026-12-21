# PICUS

Repository for the PICUS Software Architecture Design project.

## Group

- **Group number:** `G09`
- **Group name:** `Alessandrini Industries™`

## Members

| Name and surname | GitHub account | Responsibility |
|---|---|---|
| Antonio D'Angiolella | `@tonydangio99` | PRODUCT OWNER |
| Antonio Iardino | `@antoiardino` | DEVELOPER |
| Carmine Capone | `@H4crack` | DEVELOPER |
| Luca Natale | `@lucanatale1` | DEVELOPER |
| Antonio Caiano | `@Ant0CJ` | DEVELOPER |
| Francesco Palazzo | `@GoldenPalazzo` | SCRUM MASTER |
| Fabio Greco | `@lightskinF` | DEVELOPER |

## Project description

PICUS helps the Banco Alimentare Campania coordinate the territorial partner
organisations (OPTs) and the operators (social workers, psychologists,
mediators) that offer support measures to people in need. An OPT requests a
measure for a person it assists; the Banco finds a provider (another OPT or an
operator) by measure, availability and distance and forwards the request; the
provider accepts it and records the outcome. The Banco also manages the
measure catalogue and the accounts, sends communications with read receipts,
and reviews the quarterly reports that operators fill in through a guided
flow.

PICUS is a web application designed for both desktop and mobile screens, and
it can be installed as an app (PWA, ADR-037).

## Documentation

- [Delivery document](docs/CONSEGNA.md): summary of the project and entry point
  to the rest of the documentation
- [Requirements](docs/requirements/README.md)
- [Quality scenarios](docs/quality-scenarios/README.md)
- [Architecture](docs/architecture/README.md)
- [Architecture Decision Records](docs/adr/README.md)
- [Iteration reviews](docs/reviews/README.md)
- [Contribution workflow](CONTRIBUTING.md)
- [Restore from backup (runbook)](docs/runbook-ripristino.md)
- [External monitor](deploy/monitor/README.md)
- [Mail microservice](mail-service/README.md)
- [Load tests](load-tests/README.md)

## Build and test

### Dependencies

#### Java 21

Install Java 21 on your system following the instructions based on your
operating system:

- macOS: `brew install openjdk@21` in your terminal
- Windows 10/11: run an installer from a JDK provider, we personally suggest
  [Eclipse Temurin's JDK 21](https://adoptium.net/download?link=https%3A%2F%2Fgithub.com%2Fadoptium%2Ftemurin21-binaries%2Freleases%2Fdownload%2Fjdk-21.0.13.1%252B2%2FOpenJDK21U-jdk_x64_windows_hotspot_21.0.13.1_2.msi&vendor=Adoptium&checksum=24742e4539f122f0427e33b195c96c93a5369da1f5da95f642825ce3813ff815)
  - during the setup, enable the option that sets `JAVA_HOME`
- Linux: given the large amount of distros available, we provide a wide range
  of commands to install OpenJDK's JDK21 depending on your operating system:
  - Debian / Ubuntu / Linux Mint: `sudo apt install openjdk-21-jdk`
  - Fedora / RHEL / Rocky Linux / AlmaLinux: `sudo dnf install java-21-openjdk-devel`
  - Arch Linux: `sudo pacman -S jdk21-openjdk`
  - OpenSUSE: `sudo zypper install java-21-openjdk-devel`
  - Alpine: `sudo apk add openjdk21`

You can verify a correct installation of the JDK by running

```bash
java -version
javac -version
```

in your terminal.

#### Maven

Again, a list of handy commands for all major operating systems:

- macOS: `brew install maven`
- Linux:
  - Debian / Ubuntu / Linux Mint: `sudo apt install maven`
  - Fedora / RHEL / Rocky Linux / AlmaLinux: `sudo dnf install maven`
  - Arch Linux / Manjaro: `sudo pacman -S maven`
  - OpenSUSE: `sudo zypper install maven`
  - Alpine: `sudo apk add maven`
- Windows: we suggest installing it through a package manager
  - Using Winget: `winget install Apache.Maven`
  - Using Chocolatey: `choco install maven`
  - Using Scoop: `scoop install maven`

To check a correct install

```bash
mvn -v
```

#### PostgreSQL

The `prod` profile needs a running PostgreSQL server. Any recent version
(≥ 15) works; `compose.yaml` uses 18, which is the one we recommend.

##### Installation

- macOS:
  ```bash
  brew install postgresql@18
  brew services start postgresql@18
  ```
- Windows 10/11: use the official
  [EnterpriseDB installer](https://www.postgresql.org/download/windows/) or
  run `winget install PostgreSQL.PostgreSQL.18`. During the setup you will be
  asked for the password of the `postgres` administrator user: write it down,
  you will need it in the next step. The service starts automatically at boot.
- Linux:
  - Debian / Ubuntu / Linux Mint (the service starts automatically):
    ```bash
    sudo apt install postgresql
    ```
  - Fedora / RHEL / Rocky Linux / AlmaLinux:
    ```bash
    sudo dnf install postgresql-server
    sudo postgresql-setup --initdb
    sudo systemctl enable --now postgresql
    ```
  - Arch Linux / Manjaro:
    ```bash
    sudo pacman -S postgresql
    sudo -iu postgres initdb -D /var/lib/postgres/data
    sudo systemctl enable --now postgresql
    ```
  - OpenSUSE:
    ```bash
    sudo zypper install postgresql-server
    sudo systemctl enable --now postgresql
    ```

##### Creating the user and the database

By default the application connects to the `picus` database as the `picus`
user (see the environment variables table below). Create them once, replacing
`change-me` with a password of your choice.

Open a `psql` console as an administrator:

- Linux:
  ```bash
  sudo -u postgres psql
  ```
- macOS (Homebrew creates a superuser named after your account):
  ```bash
  psql postgres
  ```
- Windows (open "SQL Shell (psql)" from the Start menu, or from a terminal):
  ```powershell
  psql -U postgres
  ```

Then, inside the `psql` console:

```sql
CREATE USER picus WITH PASSWORD 'change-me';
CREATE DATABASE picus OWNER picus;
\q
```

##### Verification

The following command connects over TCP with username and password, exactly
like the application does:

```bash
psql -h localhost -U picus -d picus -c "SELECT 1;"
```

If you get an error such as `Ident authentication failed` or
`password authentication failed` (common on Fedora/RHEL/OpenSUSE), open the
`pg_hba.conf` file (find it with `sudo -u postgres psql -c "SHOW hba_file;"`),
change the method of the `host` lines for `127.0.0.1/32` and `::1/128` from
`ident` to `scram-sha-256`, then restart the service with
`sudo systemctl restart postgresql`.

### Tests

Run the whole test suite, as the CI does:

```bash
mvn verify
```

The tests use the in-memory H2 database, so they need neither PostgreSQL nor
Docker. The coverage report (JaCoCo) is written to
`target/site/jacoco/index.html`.

Other tests run only on demand:

- GUI tests (Playwright, JUnit tag `e2e`), excluded from `mvn verify` and from
  the CI. They start the application by themselves; Playwright downloads its
  browser on the first run:
  ```bash
  mvn test -Dtest='*E2ETest' -Dsurefire.excludedGroups=none
  ```
- Mutation testing (PIT), report in `target/pit-reports/index.html`:
  ```bash
  mvn clean test-compile org.pitest:pitest-maven:mutationCoverage -Djacoco.skip=true
  ```
- Load test of QS#31 (k6): see [load-tests/README.md](load-tests/README.md).

## Run

### Development

Development, with an in-memory H2 database and demo data (lost at every restart):

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Access the webpage at `http://localhost:8080`.

#### Demo accounts

The `dev` and `demo` profiles create a set of demo accounts, all with the
password `password`. The login page lists the main ones:

| Role | Email |
|---|---|
| Banco (administrator) | `admin@banco.it` |
| OPT | `aversa@opt.it` |
| Operatore | `rossi@operatore.it` |
| External operator of an OPT (`ESTERNO_OPT`) | `conti@operatore.it` |

The other OPTs and operators are in
[`DemoDataBootstrap.java`](src/main/java/it/unina/picus/DemoDataBootstrap.java).

#### Emails in development

The `dev` profile sends the emails (new account credentials, password recovery)
to [Mailpit](https://mailpit.axllent.org/), a test SMTP server that keeps them
instead of delivering them (ADR-023). Start it before the application:

```bash
docker compose up -d mailpit
```

and read the emails at `http://localhost:8025`. `compose.yaml` needs
`PICUS_DB_PASSWORD` even for Mailpit alone: set it in `.env` (any value is
fine if you only use the `dev` profile). Without Mailpit the application still
works, and each email only leaves a warning in the log.

### Full deployment with Docker (ADR-033)

The `deploy` profile of `compose.yaml` runs the whole server: the application
built from the `Dockerfile`, PostgreSQL, the mail microservice
(`mail-service/`, ADR-036), an Nginx reverse proxy that shows a maintenance
page when the application is down, and an encrypted database backup every
hour. Every container restarts on its own after a crash.

Put the variables in a `.env` file next to `compose.yaml` (it is ignored by
git), then:

```bash
docker compose --profile deploy up -d --build
```

| Variable | Default | Meaning |
|---|---|---|
| `PICUS_DB_PASSWORD` | none, required | database password |
| `PICUS_DATA_KEY` | none, required | personal data key, 32 bytes in Base64 (ADR-027), e.g. `openssl rand -base64 32` |
| `PICUS_BACKUP_PASSPHRASE` | none, required | passphrase of the backups, different from `PICUS_DATA_KEY` |
| `PICUS_BACKUP_DIR` | `./backups` | where backups go; in production a share on another machine |
| `PICUS_HTTP_PORT` | `80` | port of the proxy, the users' entry point |
| `PICUS_MONITOR_ALLOW` | `127.0.0.1` | address of the external monitor, the only one allowed on `/actuator/health` |
| `PICUS_SMTP_HOST` | `mailpit` | SMTP server the mail microservice sends to |
| `PICUS_SMTP_PORT` | `1025` | port of the SMTP server |
| `PICUS_SMTP_USERNAME`, `PICUS_SMTP_PASSWORD` | empty | SMTP credentials |
| `PICUS_MAIL_FROM` | `noreply@picus.local` | sender of the emails |
| `PICUS_MAIL_INTERNAL_TOKEN` | empty | shared secret between the application and the mail microservice; when set, the microservice rejects calls without it |

Keep `PICUS_DATA_KEY` and `PICUS_BACKUP_PASSPHRASE` apart from the backups:
without them a backup cannot be restored. The external monitor runs on another
machine (`deploy/monitor/README.md`); the restore procedure is in
`docs/runbook-ripristino.md`.

The default SMTP server is Mailpit, which belongs to the `dev` profile: with
`--profile deploy` alone it does not start and the emails are not delivered
(the application keeps working and logs the failure). For a demo, start it
together with the rest and read the emails at `http://localhost:8025`:

```bash
docker compose --profile deploy --profile dev up -d --build
```

To deliver real emails, point the `PICUS_SMTP_*` variables to a real SMTP
server.

The proxy serves plain HTTP: TLS is not configured yet. Browsers install PICUS
as an app (PWA, ADR-037) only over HTTPS or on `localhost`, so from other
machines the deployed server works in the browser but cannot be installed.

### Local run with PostgreSQL (`prod` profile)

To go to production use the
[full deployment with Docker](#full-deployment-with-docker-adr-033). This
section is for developers who want to run the application from Maven or the
IDE against PostgreSQL (ADR-004), for instance to keep data across restarts or
to run the load tests. The database endpoint, the credentials and the personal
data key are read from environment variables:

| Variable | Default | Used by |
|---|---|---|
| `PICUS_DB_URL` | `jdbc:postgresql://localhost:5432/picus` | app |
| `PICUS_DB_USERNAME` | `picus` | app, compose |
| `PICUS_DB_PASSWORD` | none, required | app, compose |
| `PICUS_DB_NAME` | `picus` | compose |
| `PICUS_DB_PORT` | `5432` | compose |
| `PICUS_DATA_KEY` | none, required | app |

`PICUS_DATA_KEY` is the personal data key, 32 bytes in Base64 (ADR-027): the
`prod` profile does not start without it. Generate it once and keep it, because
personal data saved with one key cannot be read with another.

With a locally installed PostgreSQL (see [PostgreSQL](#postgresql)), on
Linux / macOS:

```bash
export PICUS_DB_PASSWORD=change-me
export PICUS_DATA_KEY=<your key>   # generate it once with: openssl rand -base64 32
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

On Windows (PowerShell):

```powershell
$env:PICUS_DB_PASSWORD="change-me"
$env:PICUS_DATA_KEY="<your key>"
# generate it once with:
# [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
mvn spring-boot:run "-Dspring-boot.run.profiles=prod"
```

With Docker instead, `docker compose up -d` (without `--profile deploy`)
starts only a PostgreSQL container configured with the same variables, so run
it after the `export` and before `mvn`.

Hibernate creates the tables on the first run; data is kept across restarts.

Add the `demo` profile (`-Dspring-boot.run.profiles=prod,demo`) to load the
demo data into PostgreSQL; it is inserted only if the database is still empty.

## NixOS support (and Nix in general)

The repository ships a `flake.nix` with a development shell that provides the
JDK, Maven, PostgreSQL and `openssl` (LibreSSL, used to generate
`PICUS_DATA_KEY`) without installing anything system-wide. Flakes must be
enabled (`experimental-features = nix-command flakes`).

LibreSSL's `openssl` prints `can't open config file: etc/ssl/openssl.cnf`:
the warning is harmless, the key is generated anyway.

### Entering the dev shell

```bash
nix develop
```

If you use [direnv](https://direnv.net/) with `nix-direnv`, create a `.envrc`
file containing `use flake`: the shell will activate automatically whenever
you enter the project folder.

From here you can run the `dev` profile (in-memory H2) as described above,
with no further dependencies.

### Local PostgreSQL inside the dev shell

The dev shell sets `PGDATA` and `PGHOST` so that the PostgreSQL cluster lives
in the project's `.postgres/` folder (ignored by git) and does not interfere
with a system-wide PostgreSQL.

First-time initialization:

```bash
initdb -D "$PGDATA" -U postgres --auth=trust
pg_ctl start -l "$PGHOST/postgres.log" -o "-k $PGHOST"
psql -U postgres -c "CREATE USER picus WITH PASSWORD 'change-me';"
psql -U postgres -c "CREATE DATABASE picus OWNER picus;"
```

Afterwards, just start the server:

```bash
pg_ctl start -l "$PGHOST/postgres.log" -o "-k $PGHOST"
```

and stop it when you are done:

```bash
pg_ctl stop
```

Then run the application as usual (see
[Local run with PostgreSQL](#local-run-with-postgresql-prod-profile)):

```bash
export PICUS_DB_PASSWORD=change-me
export PICUS_DATA_KEY=<your key>   # generate it once with: openssl rand -base64 32
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

> The cluster is initialized with `--auth=trust`, so any password is accepted.
> This is fine for local development, not for a real server.

If port 5432 is already taken (for instance by a system-wide PostgreSQL),
start the server on another port and point the application to it:

```bash
pg_ctl start -l "$PGHOST/postgres.log" -o "-k $PGHOST -p 5433"
export PGPORT=5433
export PICUS_DB_URL=jdbc:postgresql://localhost:5433/picus
```

### Alternative: PostgreSQL as a NixOS system service

If you prefer an always-on PostgreSQL, add this to your system configuration
(`configuration.nix`):

```nix
services.postgresql = {
  enable = true;
  package = pkgs.postgresql_18;
  ensureDatabases = [ "picus" ];
  ensureUsers = [
    { name = "picus"; ensureDBOwnership = true; }
  ];
};
```

Run `sudo nixos-rebuild switch`, then set the user's password:

```bash
sudo -u postgres psql -c "ALTER USER picus PASSWORD 'change-me';"
```

