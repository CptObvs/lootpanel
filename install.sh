#!/usr/bin/env bash
# Installs or updates LootPanel with Docker on Debian and Ubuntu.
#
#   curl -fsSL https://raw.githubusercontent.com/CptObvs/lootpanel/main/install.sh | sudo bash
#
# Optional variables: INSTALL_DIR, BRANCH, SITE_ADDRESS (a domain, or a port like :8080)
set -euo pipefail

INSTALL_DIR="${INSTALL_DIR:-/opt/lootpanel}"
BRANCH="${BRANCH:-main}"
REPOSITORY="https://github.com/CptObvs/lootpanel.git"
FRONTEND="https://github.com/CptObvs/lootpanel-web.git#main"

info() { printf '\n\033[1;35m==>\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33mWarning:\033[0m %s\n' "$*" >&2; }
fail() { printf '\033[1;31mError:\033[0m %s\n' "$*" >&2; exit 1; }

check_system() {
    [[ $EUID -eq 0 ]] || fail "Please run as root, e.g. with sudo."
    [[ "$INSTALL_DIR" =~ ^/[A-Za-z0-9._/-]+$ ]] || fail "INSTALL_DIR must be an absolute path without spaces."
    # shellcheck disable=SC1091
    . /etc/os-release
    [[ "$ID" == debian || "$ID" == ubuntu ]] || fail "Only Debian and Ubuntu are supported, found: ${PRETTY_NAME:-$ID}"

    local memory_mb disk_gb
    memory_mb=$(awk '/MemTotal|SwapTotal/ {sum += $2} END {print int(sum / 1024)}' /proc/meminfo)
    disk_gb=$(df --output=avail -BG / | tail -1 | tr -dc 0-9)
    ((memory_mb >= 1900)) || warn "Only ${memory_mb} MB of memory and swap. The browser-based bots need about 2 GB."
    ((disk_gb >= 12)) || warn "Only ${disk_gb} GB of free disk space. The images need about 10 GB."
}

install_packages() {
    info "Installing required packages"
    export DEBIAN_FRONTEND=noninteractive
    apt-get update -qq
    apt-get install -y -qq ca-certificates curl git iproute2 >/dev/null

    if docker compose version >/dev/null 2>&1; then return; fi
    info "Installing Docker"
    install -m 0755 -d /etc/apt/keyrings
    curl -fsSL "https://download.docker.com/linux/$ID/gpg" -o /etc/apt/keyrings/docker.asc
    chmod a+r /etc/apt/keyrings/docker.asc
    echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/$ID $VERSION_CODENAME stable" \
        > /etc/apt/sources.list.d/docker.list
    apt-get update -qq
    apt-get install -y -qq docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin >/dev/null
}

download() {
    if [[ -d "$INSTALL_DIR/.git" ]]; then
        info "Updating $INSTALL_DIR"
        git -C "$INSTALL_DIR" fetch -q origin "$BRANCH"
        git -C "$INSTALL_DIR" checkout -q "$BRANCH"
        git -C "$INSTALL_DIR" merge -q --ff-only FETCH_HEAD || \
            fail "Cannot update $INSTALL_DIR: it has local changes or is from before version 3, see docs/installation.md."
    else
        info "Downloading to $INSTALL_DIR"
        git clone -q --branch "$BRANCH" "$REPOSITORY" "$INSTALL_DIR"
    fi
    cd "$INSTALL_DIR"
    # Continue with the downloaded script, it may do more than this one.
    if [[ -z "${LOOTPANEL_CONTINUED:-}" ]]; then
        export LOOTPANEL_CONTINUED=1 INSTALL_DIR BRANCH
        exec bash install.sh
    fi
}

ask_site_address() {
    if [[ -z "${SITE_ADDRESS:-}" ]] && { : </dev/tty; } 2>/dev/null; then
        echo
        echo "Domain for HTTPS, e.g. miner.example.com. Its DNS must point to this server already."
        read -r -p "Leave empty for plain HTTP on port 80: " SITE_ADDRESS </dev/tty
    fi
    SITE_ADDRESS="${SITE_ADDRESS:-:80}"
    if [[ "$SITE_ADDRESS" =~ ^:[0-9]{1,5}$ ]]; then
        warn "Without a domain, passwords are sent unencrypted. Use this only in your own network or behind HTTPS."
    elif [[ ! "$SITE_ADDRESS" =~ ^([A-Za-z0-9-]+\.)+[A-Za-z]{2,}$ ]]; then
        fail "Not a valid domain or port: $SITE_ADDRESS"
    fi
}

check_ports() {
    local port ports=("${SITE_ADDRESS#:}")
    [[ "$SITE_ADDRESS" == :* ]] || ports=(80 443)
    for port in 8000 "${ports[@]}"; do
        if [[ -n "$(ss -Hltn "sport = :$port")" ]]; then
            fail "Port $port is already in use. Stop that program, or choose another web port: SITE_ADDRESS=:8080"
        fi
    done
}

create_env() {
    info "Creating the configuration in $INSTALL_DIR/.env"
    local timezone
    timezone=$(cat /etc/timezone 2>/dev/null || true)
    [[ "$timezone" =~ ^(|UTC|Etc/.*)$ ]] && timezone="Europe/Berlin"
    cat > .env <<EOF
# All settings: .env.example
# Apply changes with: docker compose up -d
SITE_ADDRESS=$SITE_ADDRESS
DATA_DIR=$INSTALL_DIR/data
DOCKER_TIMEZONE=$timezone
EOF
}

# The database gets a port that is only reachable from this server, and a password of its own.
add_database_settings() {
    [[ -z "$(setting DB_PASSWORD)" ]] || return 0
    local port=5433
    while [[ -n "$(ss -Hltn "sport = :$port")" ]]; do port=$((port + 1)); done
    printf '\nDB_PORT=%s\nDB_PASSWORD=%s\n' "$port" "$(head -c 24 /dev/urandom | base64 | tr -dc A-Za-z0-9)" >> .env
}

# Value from .env, or the default from .env.example
setting() {
    sed -n "s/^$1=//p" .env.example .env | tail -1 | tr -d "\"'"
}

# Tell compose.yaml which versions it builds, for the update check in the admin area.
select_versions() {
    local frontend url ref
    API_COMMIT=$(git rev-parse HEAD)
    export API_COMMIT
    frontend=$(setting FRONTEND_CONTEXT)
    frontend=${frontend:-$FRONTEND}
    [[ "$frontend" == https://*#* ]] || return 0 # a local folder
    url=${frontend%#*}
    ref=${frontend##*#}
    WEB_COMMIT=$(git ls-remote "$url" "$ref" | awk 'NR == 1 {print $1}')
    [[ -n "$WEB_COMMIT" ]] || fail "Could not find $ref in $url."
    export WEB_COMMIT FRONTEND_CONTEXT="$url#$WEB_COMMIT"
}

build() {
    info "Building"
    # One after the other: a small server has not enough memory for both.
    docker compose build api
    docker compose build web
}

# Remove images that a new version has replaced: they have lost their name.
# Docker keeps those that a bot still uses, the backend removes them later.
remove_old_images() {
    local image
    for image in "$@"; do
        [[ "$(docker image inspect --format '{{len .RepoTags}}' "$image" 2>/dev/null)" == 0 ]] || continue
        docker rmi "$image" >/dev/null 2>&1 || true
    done
}

installed_images() {
    local image
    for image in lootpanel-api lootpanel-web "$(setting DROPS_DOCKER_IMAGE)" "$(setting KICK_DOCKER_IMAGE)" \
        "$(setting POINTS_DOCKER_IMAGE)" "$(setting GAMES_DOCKER_IMAGE)"; do
        docker images --quiet --no-trunc "$image"
    done
}

pull_bot_images() {
    info "Downloading the bots"
    local name image
    for name in DROPS_DOCKER_IMAGE KICK_DOCKER_IMAGE POINTS_DOCKER_IMAGE GAMES_DOCKER_IMAGE; do
        image=$(setting "$name")
        docker pull -q "$image" || warn "Could not download $image. It will be downloaded at the first start."
    done
}

# Lets the update button in the admin area work: systemd waits for a file that the backend creates.
install_updater() {
    [[ -d /run/systemd/system ]] || return 0
    local folder="$1/update" unit=/etc/systemd/system/lootpanel-update
    install -d -m 700 "$folder"
    [[ -f "$folder/state" ]] || echo ready > "$folder/state"
    cat > "$unit.service" <<EOF
[Unit]
Description=Update of LootPanel

[Service]
Type=oneshot
ExecStart=$INSTALL_DIR/update.sh $folder
Environment=HOME=/root
TimeoutStartSec=1h
EOF
    cat > "$unit.path" <<EOF
[Unit]
Description=Waits for updates of LootPanel that are started in the admin area

[Path]
PathExists=$folder/request

[Install]
WantedBy=multi-user.target
EOF
    systemctl daemon-reload
    systemctl enable -q --now lootpanel-update.path
}

start() {
    info "Starting"
    if ! docker compose up -d --remove-orphans --wait --wait-timeout 300; then
        docker compose logs --tail 30 api >&2
        fail "LootPanel did not start. The reason should be in the messages above."
    fi
}

show_result() {
    local site user password_file="$1/initial-password.txt"
    site=$(setting SITE_ADDRESS)
    if [[ "$site" == *.* ]]; then
        site="https://$site"
    else
        [[ "$site" == :80 ]] && site=""
        site="http://$(hostname -I | awk '{print $1}')$site"
    fi
    info "Done: $site"
    if [[ -f "$password_file" ]]; then
        user=$(setting RESET_PASSWORD_FOR)
        echo "User:     ${user:-admin}"
        echo "Password: $(cat "$password_file")"
        echo "Please change the password in the settings."
    fi
}

main() {
    check_system
    install_packages
    download

    if [[ ! -f .env ]]; then
        ask_site_address
        check_ports
        create_env
    fi
    chmod 600 .env
    add_database_settings
    local data_dir
    data_dir=$(setting DATA_DIR)
    [[ "$data_dir" == /* ]] || fail "Please set DATA_DIR in $INSTALL_DIR/.env to an absolute path."
    [[ "$data_dir" != *[[:space:]]* ]] || fail "DATA_DIR in $INSTALL_DIR/.env must not contain spaces."
    install -d -m 700 "$data_dir"

    local old_images
    mapfile -t old_images < <(installed_images)
    select_versions
    build
    pull_bot_images

    start
    install_updater "$data_dir"
    remove_old_images "${old_images[@]}"
    show_result "$data_dir"
}

# On one line at the end: an incomplete download runs nothing, and an update may replace this file.
main "$@"; exit
