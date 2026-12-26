# Deployment guide (Ubuntu 24.04 server)

One small VPS (1 vCPU, 2 GB RAM is enough for a single shop) running the app, PostgreSQL and a reverse proxy.

```
Internet --HTTPS--> Caddy (80/443) --> app (127.0.0.1:8080) --> PostgreSQL (localhost:5432)
```

Replace `pos.yourshop.lk`, `pos_app` and every `CHANGE_ME` below. Commands marked `# local` run on your own computer.

> These steps use standard Ubuntu tools, but read each one before you run it. Test the whole procedure on a throw-away server first.

## 1. Server basics

1. Create the server (Ubuntu 24.04) and point a DNS **A record** `pos.yourshop.lk` to its IP.
2. Log in over SSH with a **key** (disable password login), then:
   ```bash
   sudo apt update && sudo apt upgrade -y
   sudo timedatectl set-timezone Asia/Colombo
   ```
   **The timezone matters.** The app stamps sales with local time and reports group them by local date. A server in UTC would put evening sales on the wrong day.
3. Firewall (only SSH and web traffic; PostgreSQL and the app are never exposed):
   ```bash
   sudo ufw allow OpenSSH
   sudo ufw allow 80/tcp
   sudo ufw allow 443/tcp
   sudo ufw enable
   ```

## 2. Java and PostgreSQL

```bash
sudo apt install -y openjdk-21-jre-headless postgresql
java -version          # 21
```

PostgreSQL listens on `localhost` only by default. Check: `sudo ss -ltnp | grep 5432` must show `127.0.0.1`, not `0.0.0.0`.

Create the database owned by a dedicated role (not the `postgres` superuser):

```bash
sudo -u postgres psql <<'SQL'
CREATE ROLE pos_app LOGIN PASSWORD 'CHANGE_ME_long_random_password';
CREATE DATABASE pos OWNER pos_app;
REVOKE ALL ON DATABASE pos FROM PUBLIC;
SQL
```

Use a **fresh, empty** database: Flyway creates all tables on the first start (`V1` is the full baseline).

## 3. The application

```bash
sudo useradd --system --home /opt/pos --shell /usr/sbin/nologin pos
sudo mkdir -p /opt/pos /etc/pos
sudo chown pos:pos /opt/pos
```

Build and upload the jar:

```bash
# local (Docker must be running: the tests start a PostgreSQL container)
./mvnw clean package
scp target/backend-0.0.1-SNAPSHOT.jar you@SERVER_IP:/tmp/backend.jar

# on the server
sudo install -o pos -g pos -m 640 /tmp/backend.jar /opt/pos/backend.jar
```

Settings file (secrets live here, readable by root only):

```bash
sudo tee /etc/pos/pos.env >/dev/null <<'EOF'
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://localhost:5432/pos
DB_USERNAME=pos_app
DB_PASSWORD=CHANGE_ME_long_random_password
CORS_ALLOWED_ORIGINS=https://pos.yourshop.lk

# FIRST START ONLY: creates the first ADMIN. Remove ADMIN_PASSWORD after the first start (see step 6).
ADMIN_USERNAME=owner
ADMIN_PASSWORD=CHANGE_ME_strong_admin_password
ADMIN_FULL_NAME=Store Owner
EOF
sudo chmod 600 /etc/pos/pos.env
```

`CORS_ALLOWED_ORIGINS` is the address the web client is served from. The app refuses to start if it is missing.

systemd service, `/etc/systemd/system/pos.service`:

```ini
[Unit]
Description=POS backend
After=network.target postgresql.service
Requires=postgresql.service

[Service]
User=pos
Group=pos
WorkingDirectory=/opt/pos
EnvironmentFile=/etc/pos/pos.env
ExecStart=/usr/bin/java -Xmx512m -jar /opt/pos/backend.jar
Restart=on-failure
RestartSec=5
NoNewPrivileges=true
ProtectSystem=full
PrivateTmp=true

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now pos
journalctl -u pos -f       # watch the start; Ctrl+C to leave
```

You should see Flyway creating the schema and `First ADMIN user 'owner' created`.

## 4. HTTPS with Caddy

Caddy gets and renews the Let's Encrypt certificate by itself, and sends the `X-Forwarded-*` headers the app needs (so cookies get `Secure` and the HSTS header is sent).

```bash
sudo apt install -y caddy
sudo tee /etc/caddy/Caddyfile >/dev/null <<'EOF'
pos.yourshop.lk {
    encode gzip
    reverse_proxy 127.0.0.1:8080
}
EOF
sudo systemctl reload caddy
```

## 5. Check it

```bash
curl -i https://pos.yourshop.lk/api/auth/csrf
```

Expected: `204`, a `Set-Cookie: XSRF-TOKEN=...; Secure` header and a `Strict-Transport-Security` header.
Then log in (`/api/auth/login`) with the first admin.

## 6. After the first start

1. Remove `ADMIN_PASSWORD` from `/etc/pos/pos.env`, then `sudo systemctl restart pos`. (The seeder does nothing once an admin exists.)
2. Log in and **change the admin password** (`PATCH /api/users/me/password`).
3. Open the store settings (`PUT /api/store-settings`): store name, address, phone, receipt footer, cash drawer on/off.

## 7. Backups (do this before real data goes in)

Daily dump, kept 14 days, `/usr/local/bin/pos-backup.sh`:

```bash
#!/bin/bash
set -euo pipefail
DIR=/var/backups/pos
mkdir -p "$DIR"
sudo -u postgres pg_dump -Fc pos > "$DIR/pos-$(date +%F).dump"
find "$DIR" -name 'pos-*.dump' -mtime +14 -delete
```

```bash
sudo chmod 700 /usr/local/bin/pos-backup.sh
echo '0 2 * * * root /usr/local/bin/pos-backup.sh' | sudo tee /etc/cron.d/pos-backup
```

- **Copy the dumps off the server** (another provider/bucket, e.g. `rclone` or `rsync`). A backup on the same disk is lost with the server.
- **Test a restore** on a spare database now, not on the day you need it:
  ```bash
  sudo -u postgres createdb pos_restore_test
  sudo -u postgres pg_restore -d pos_restore_test /var/backups/pos/pos-YYYY-MM-DD.dump
  sudo -u postgres dropdb pos_restore_test
  ```

## 8. Updating the app

1. Back up first: `sudo /usr/local/bin/pos-backup.sh`
2. Upload the new jar as in step 3, then `sudo systemctl restart pos`.
3. Flyway applies new migrations automatically on start. Watch `journalctl -u pos -f`.

Everyone is logged out on a restart (sessions are in memory). Open shifts are **not** affected, they live in the database.

## Security checklist

- [ ] SSH: key login only, no root login; optionally `fail2ban`
- [ ] `ufw` active: only 22, 80, 443 open
- [ ] PostgreSQL listens on localhost; the app uses `pos_app`, not `postgres`
- [ ] `/etc/pos/pos.env` is `chmod 600`; no secrets in git
- [ ] `ADMIN_PASSWORD` removed after the first start; admin password changed
- [ ] HTTPS works; the cookie has `Secure`
- [ ] Backups run daily, are copied off the server, and a restore was tested
- [ ] `sudo apt upgrade` regularly (or `unattended-upgrades`)