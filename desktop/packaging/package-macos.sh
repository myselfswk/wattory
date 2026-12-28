#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
DIST_DIR="$SCRIPT_DIR/dist/wattory-macos"

cd "$DESKTOP_DIR"
cargo build --release -p wattory-app

mkdir -p "$DIST_DIR"
cp "target/release/wattory-app" "$DIST_DIR/wattory"
cp "../README.md" "$DIST_DIR/README.md"
cp "../LICENSE" "$DIST_DIR/LICENSE"

tar -C "$SCRIPT_DIR/dist" -czf "$SCRIPT_DIR/dist/wattory-macos-portable.tar.gz" "wattory-macos"
echo "Created portable macOS archive: $SCRIPT_DIR/dist/wattory-macos-portable.tar.gz"
echo "Note: codesign and xcrun notarytool require the owner's Apple Developer ID credentials."
