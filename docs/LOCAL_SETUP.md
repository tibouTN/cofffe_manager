# Local setup (Fedora + Podman)

## One-time install

```bash
sudo dnf install podman podman-docker podman-compose
systemctl --user enable --now podman.socket
echo 'export DOCKER_HOST=unix://$XDG_RUNTIME_DIR/podman/podman.sock' >> ~/.bashrc
source ~/.bashrc
```

- `podman-docker` provides the `docker` command (it runs Podman underneath).
- `podman-compose` runs `docker-compose.yml` files.
- The socket + `DOCKER_HOST` lets Testcontainers (used by `./mvnw verify`) find Podman.

Check: `docker ps` should print an empty table, not an error.

## Every day

```bash
cd ~/Projects/coffe_manager
docker compose up -d postgres          # start the database
cd backend
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run   # run the API on http://127.0.0.1:8080
./mvnw verify                          # run all tests
```

Stop the database: `docker compose down` (add `-v` to also wipe its data).
