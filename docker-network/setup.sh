#!/usr/bin/env bash
# Gives Docker a network of its own, with a web server in front of LootPanel.
# See docs/installation.md, "Separate network for Docker".
#
#   sudo ./docker-network/setup.sh           sets it up, takes effect after a restart of the server
#   sudo ./docker-network/setup.sh --undo    removes it again
set -euo pipefail

SOURCE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
ENV_FILE="$SOURCE/../.env"
UNITS=/etc/systemd/system

fail() { printf 'Error: %s\n' "$*" >&2; exit 1; }

# Replace a line of .env, or add it.
set_variable() {
    if grep -q "^$1=" "$ENV_FILE"; then
        sed -i "s|^$1=.*|$1=$2|" "$ENV_FILE"
    else
        printf '\n%s=%s\n' "$1" "$2" >> "$ENV_FILE"
    fi
}

[[ $EUID -eq 0 ]] || fail "Please run as root, e.g. with sudo."

if [[ "${1:-}" == --undo ]]; then
    systemctl disable docker-network.service
    rm -f "$UNITS/docker-network.service" "$UNITS/containerd.service.d/containerd.conf" \
        "$UNITS/docker.service.d/docker.conf"
    systemctl daemon-reload
    echo "Removed. Change SITE_ADDRESS and TRUSTED_PROXIES in .env, then restart the server."
    exit
fi

[[ -f "$ENV_FILE" ]] || fail "Install LootPanel first, there is no .env yet."
for program in ip iptables nsenter dockerd containerd; do
    command -v "$program" >/dev/null || fail "$program is missing."
done
if ! grep -E '^nameserver' /etc/resolv.conf | grep -qv 'nameserver 127\.'; then
    fail "/etc/resolv.conf needs a DNS server that does not run on this server, e.g. nameserver 1.1.1.1"
fi

install -Dm644 "$SOURCE/docker-network.service" -t "$UNITS"
install -Dm644 "$SOURCE/containerd.conf" -t "$UNITS/containerd.service.d"
install -Dm644 "$SOURCE/docker.conf" -t "$UNITS/docker.service.d"
systemctl daemon-reload
systemctl enable docker-network.service

set_variable SITE_ADDRESS :8090
set_variable TRUSTED_PROXIES 10.213.77.1
grep -q "^BOT_UI_PORT=." "$ENV_FILE" || set_variable BOT_UI_PORT 8443

echo "Done. Restart the server, then let your web server pass visitors on to http://10.213.77.2:8090/,"
echo "both from the normal address and from port $(sed -n 's/^BOT_UI_PORT=//p' "$ENV_FILE"). See docs/installation.md."
