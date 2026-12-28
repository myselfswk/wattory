#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
DIST_DIR="$SCRIPT_DIR/dist/wattory-linux-x64"

cd "$DESKTOP_DIR"
cargo build --release -p wattory-app

mkdir -p "$DIST_DIR"
cp "target/release/wattory-app" "$DIST_DIR/wattory"
cp "../README.md" "$DIST_DIR/README.md"
cp "../LICENSE" "$DIST_DIR/LICENSE"

cat <<'EOF' > "$DIST_DIR/RUNTIME_DEPENDENCIES.txt"
Wattory Linux Runtime Dependencies:
- libgtk-3-0 (GTK 3)
- libgl1 (OpenGL)
- libxkbcommon0
- libdbus-1-3 (UPower D-Bus)
- libayatana-appindicator3-1 (optional, for system tray)
EOF

tar -C "$SCRIPT_DIR/dist" -czf "$SCRIPT_DIR/dist/wattory-linux-x64-portable.tar.gz" "wattory-linux-x64"
echo "Created portable Linux archive: $SCRIPT_DIR/dist/wattory-linux-x64-portable.tar.gz"
