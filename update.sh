#!/usr/bin/env bash
# Installs the newest version after a click on "Update" in the admin area.
# Started by the systemd unit that install.sh sets up. The backend reads the files in data/update.
set -uo pipefail

INSTALL_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
BRANCH=$(git -C "$INSTALL_DIR" branch --show-current)
export INSTALL_DIR BRANCH
FOLDER=${1:?Usage: update.sh <data folder>/update}

main() {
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
