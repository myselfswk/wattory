#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
DIST_DIR="$SCRIPT_DIR/dist"
PORTABLE_DIR="$DIST_DIR/wattory-macos"
APP_BUNDLE="$DIST_DIR/Wattory.app"
APP_CONTENTS="$APP_BUNDLE/Contents"
APP_MACOS="$APP_CONTENTS/MacOS"
APP_RESOURCES="$APP_CONTENTS/Resources"
ARCH="$(uname -m)"

cd "$DESKTOP_DIR"
cargo build --release -p wattory-app

BIN_PATH="$DESKTOP_DIR/target/release/wattory-app"
if [ ! -f "$BIN_PATH" ]; then
    echo "Error: release binary not found at $BIN_PATH" >&2
    exit 1
fi

rm -rf "$PORTABLE_DIR" "$APP_BUNDLE"
mkdir -p "$PORTABLE_DIR" "$APP_MACOS" "$APP_RESOURCES"

# Standalone portable executable
cp "$BIN_PATH" "$PORTABLE_DIR/wattory"
chmod +x "$PORTABLE_DIR/wattory"
cp "../README.md" "$PORTABLE_DIR/README.md"
cp "../LICENSE" "$PORTABLE_DIR/LICENSE"

# Proper macOS .app bundle
cp "$BIN_PATH" "$APP_MACOS/wattory"
chmod +x "$APP_MACOS/wattory"

cat > "$APP_CONTENTS/Info.plist" <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleDevelopmentRegion</key>
    <string>en</string>
    <key>CFBundleDisplayName</key>
    <string>Wattory</string>
    <key>CFBundleExecutable</key>
    <string>wattory</string>
    <key>CFBundleIconFile</key>
    <string>wattory</string>
    <key>CFBundleIdentifier</key>
    <string>app.wattory.desktop</string>
    <key>CFBundleInfoDictionaryVersion</key>
    <string>6.0</string>
    <key>CFBundleName</key>
    <string>Wattory</string>
    <key>CFBundlePackageType</key>
    <string>APPL</string>
    <key>CFBundleShortVersionString</key>
    <string>0.1.0</string>
    <key>CFBundleVersion</key>
    <string>0.1.0</string>
    <key>LSMinimumSystemVersion</key>
    <string>11.0</string>
    <key>NSHighResolutionCapable</key>
    <true/>
</dict>
</plist>
PLIST

# Generate .icns from assets/logo.png if sips & iconutil are available
LOGO_PNG="$DESKTOP_DIR/assets/logo.png"
if [ -f "$LOGO_PNG" ] && command -v sips >/dev/null 2>&1 && command -v iconutil >/dev/null 2>&1; then
    ICONSET_DIR="$(mktemp -d)/wattory.iconset"
    mkdir -p "$ICONSET_DIR"
    sips -z 16 16     "$LOGO_PNG" --out "$ICONSET_DIR/icon_16x16.png" >/dev/null
    sips -z 32 32     "$LOGO_PNG" --out "$ICONSET_DIR/icon_16x16@2x.png" >/dev/null
    sips -z 32 32     "$LOGO_PNG" --out "$ICONSET_DIR/icon_32x32.png" >/dev/null
    sips -z 64 64     "$LOGO_PNG" --out "$ICONSET_DIR/icon_32x32@2x.png" >/dev/null
    sips -z 128 128   "$LOGO_PNG" --out "$ICONSET_DIR/icon_128x128.png" >/dev/null
    sips -z 256 256   "$LOGO_PNG" --out "$ICONSET_DIR/icon_128x128@2x.png" >/dev/null
    sips -z 256 256   "$LOGO_PNG" --out "$ICONSET_DIR/icon_256x256.png" >/dev/null
    sips -z 512 512   "$LOGO_PNG" --out "$ICONSET_DIR/icon_256x256@2x.png" >/dev/null
    sips -z 512 512   "$LOGO_PNG" --out "$ICONSET_DIR/icon_512x512.png" >/dev/null
    sips -z 1024 1024 "$LOGO_PNG" --out "$ICONSET_DIR/icon_512x512@2x.png" >/dev/null
    iconutil -c icns "$ICONSET_DIR" -o "$APP_RESOURCES/wattory.icns"
    rm -rf "$(dirname "$ICONSET_DIR")"
fi

# Sign bundle (Developer ID if provided, otherwise local ad-hoc signature)
if command -v codesign >/dev/null 2>&1; then
    SIGN_ID="${APPLE_SIGNING_IDENTITY:--}"
    codesign --force --deep --sign "$SIGN_ID" "$APP_BUNDLE"
fi

# Package .tar.gz (contains Wattory.app + standalone wattory binary)
cp -R "$APP_BUNDLE" "$PORTABLE_DIR/Wattory.app"
tar -C "$DIST_DIR" -czf "$DIST_DIR/wattory-macos-$ARCH-portable.tar.gz" "wattory-macos"

# Package .dmg if hdiutil is available
DMG_PATH="$DIST_DIR/Wattory-macOS-$ARCH.dmg"
if command -v hdiutil >/dev/null 2>&1; then
    rm -f "$DMG_PATH"
    hdiutil create -volname "Wattory" -srcfolder "$APP_BUNDLE" -ov -format UDZO "$DMG_PATH" >/dev/null
    echo "Created macOS disk image: $DMG_PATH"
fi

echo "Created macOS app bundle: $APP_BUNDLE"
echo "Created macOS executable: $PORTABLE_DIR/wattory"
echo "Created portable macOS archive: $DIST_DIR/wattory-macos-$ARCH-portable.tar.gz"
