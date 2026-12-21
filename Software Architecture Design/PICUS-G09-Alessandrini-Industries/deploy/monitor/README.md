# External monitor (ADR-033)

[Uptime Kuma](https://github.com/louislam/uptime-kuma) polls the PICUS health
check and emails the technical manager when it fails. It must run on a machine
other than the PICUS server, otherwise it goes down together with it.

## Start

```bash
docker compose -f deploy/monitor/compose.yaml up -d
```

Open `http://<monitor-host>:3001` and create the admin account.

## Configuration

Uptime Kuma keeps its settings in its own database (the `uptime-kuma-data`
volume), so they are set once from the web UI:

1. **Settings → Notifications → Setup Notification**: type *Email (SMTP)*,
   with the SMTP server and the technical manager's address. Tick
   *Default enabled*.
2. **Add New Monitor**:

   | Field | Value | Why |
   |---|---|---|
   | Monitor Type | HTTP(s) | |
   | URL | `http://<picus-host>/actuator/health` | through the proxy |
   | Heartbeat Interval | 60 s | |
   | Retries | 1 | alert after 2 failed checks |
   | Accepted Status Codes | 200-299 | `DOWN` is `503`, the maintenance page too |

   Detection time: 2 failed checks, 60 s apart, so about 2–3 minutes (QS#30 asks
   for ≤ 5 min).

3. On the PICUS server, set `PICUS_MONITOR_ALLOW` to the public address of the
   monitor and restart the proxy (`docker compose --profile deploy up -d proxy`):
   any other address gets `403` on `/actuator/health`.

## Check

`docker compose --profile deploy stop app` on the PICUS server: within about
3 minutes the monitor turns red and the email arrives. `start app` again and
the monitor goes back to green with a second email.

The monthly availability reported by the monitor (*Uptime 30 days*) is the
measure for the "≥ 98%" target of QS#30.
