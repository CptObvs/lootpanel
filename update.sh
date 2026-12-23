#!/usr/bin/env bash
# Installs the newest version in this folder:
#
#   sudo ./update.sh
#
# The systemd unit from install.sh passes a folder after a click on "Update" in the admin area.
# The backend reads the progress there.
set -uo pipefail

INSTALL_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
BRANCH=$(git -C "$INSTALL_DIR" branch --show-current)
export INSTALL_DIR BRANCH
FOLDER=${1:-}

main() {
    [[ -n "$FOLDER" ]] || exec bash "$INSTALL_DIR/install.sh"

    rm -f "$FOLDER/request"
    echo running > "$FOLDER/state"
    # If the server is switched off meanwhile, the next click has to be possible.
    trap 'echo failed > "$FOLDER/state"' EXIT

    if bash "$INSTALL_DIR/install.sh" > "$FOLDER/log" 2>&1 < /dev/null; then
        trap - EXIT
        echo succeeded > "$FOLDER/state"
    fi
}

# On one line at the end, because the update may replace this file.
main "$@"; exit
