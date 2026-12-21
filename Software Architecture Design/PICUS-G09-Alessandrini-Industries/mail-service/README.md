# PICUS Mail Service

Standalone mail microservice extracted from the PICUS monolith. It owns the SMTP
configuration and the Thymeleaf text templates (`welcome-account`, `password-reset`,
`security-alert`) and exposes one internal endpoint:

```
POST /internal/mail/send
Header: X-Internal-Token: <secret>   (required only if PICUS_MAIL_INTERNAL_TOKEN is set)
Body:   { "to": "...", "template": "welcome-account", "variables": { ... } }
```

The monolith talks to it through `HttpMailService` (profile `mail-http`); without
that profile the monolith keeps the in-process `SmtpMailService` (rollback path).

## Run locally (dev)

```bash
docker compose up -d mailpit mail        # Mailpit SMTP + this service (profile dev)
mvn spring-boot:run "-Dspring-boot.run.profiles=dev,mail-http" -DPICUS_MAIL_SERVICE_URL=http://localhost:8080
```

Without Docker for this service: `mvn -f mail-service/pom.xml spring-boot:run`
(porta `PORT` o 8080; attenzione a non occupare la 8080 del monolith: imposta `PORT=8081`).

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `PICUS_SMTP_HOST` / `PICUS_SMTP_PORT` | `localhost` / `1025` | SMTP server (Mailpit in dev) |
| `PICUS_SMTP_USERNAME` / `PICUS_SMTP_PASSWORD` / `PICUS_SMTP_AUTH` / `PICUS_SMTP_STARTTLS` | vuoti/false | credenziali SMTP reali in prod |
| `PICUS_MAIL_FROM` | `noreply@picus.local` | mittente |
| `PICUS_MAIL_INTERNAL_TOKEN` | vuoto | se impostato, richiesto in `X-Internal-Token` |
