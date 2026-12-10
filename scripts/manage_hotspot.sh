#!/bin/bash
# AgriSentinel Hotspot (AP Mode) Management Script
# Requires NetworkManager (nmcli)

set -e

HOTSPOT_NAME="AgriSentinel-Hotspot"
SSID="AgriSentinel"
PASSWORD="${AGRI_HOTSPOT_PASS:-agri1234}"
IFACE="wlan0"
CHANNEL="6"
AP_CIDR="10.42.0.1/24"
AP_IP="10.42.0.1"
DNSMASQ_SHARED_CONF="/etc/NetworkManager/dnsmasq-shared.d/agrisentinel.conf"

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
NC='\033[0m'

check_nmcli() {
    if ! command -v nmcli &> /dev/null; then
        echo -e "${YELLOW}Error: nmcli could not be found. This script requires NetworkManager.${NC}"
        exit 1
    fi
}

validate_channel() {
    # Channels 1-11 are universally supported across US/FCC, EU, PH, and world regdoms.
    # Leaving channel unset allows NetworkManager to pick Channel 12/13/14, which many devices cannot see.
    if ! [[ "$CHANNEL" =~ ^[0-9]+$ ]] || [ "$CHANNEL" -lt 1 ] || [ "$CHANNEL" -gt 11 ]; then
        echo -e "${YELLOW}Error: --channel must be between 1 and 11 for universal device compatibility (got '$CHANNEL').${NC}"
        exit 1
    fi
}

configure_dnsmasq_shared() {
    if [ -d "/etc/NetworkManager/dnsmasq-shared.d" ]; then
        sudo tee "$DNSMASQ_SHARED_CONF" > /dev/null <<EOF
# Resolve agrisentinel.local over standard DNS in AP mode for clients without mDNS
address=/agrisentinel.local/${AP_IP}
local=/local/
EOF
    fi
}

ensure_hotspot_profile() {
    validate_channel
    if ! nmcli connection show "$HOTSPOT_NAME" &> /dev/null; then
        echo -e "${BLUE}Creating hotspot profile '$HOTSPOT_NAME'...${NC}"
        sudo nmcli connection add type wifi ifname "$IFACE" con-name "$HOTSPOT_NAME" autoconnect no ssid "$SSID"
    else
        echo -e "${BLUE}Updating hotspot profile '$HOTSPOT_NAME' with compatible AP settings...${NC}"
    fi

    # Universal AP compatibility settings:
    # - Pin channel (1-11, default 6) to avoid Channel 12/13/14 invisibility on FCC/world clients
    # - Force WPA2-Personal (proto=rsn, pairwise=ccmp, group=ccmp) to avoid WPA1 rejections on iOS/Android/Windows
    # - Disable PMF (pmf=1) to prevent 802.11w handshake failures on Broadcom brcmfmac
    # - Disable Wi-Fi powersave (powersave=2) to prevent beacon/handshake stalls
    # - Disable IPv6 in offline AP mode to avoid dual-stack RA/DNS timeouts on phones
    sudo nmcli connection modify "$HOTSPOT_NAME" \
        802-11-wireless.ssid "$SSID" \
        802-11-wireless.mode ap \
        802-11-wireless.band bg \
        802-11-wireless.channel "$CHANNEL" \
        802-11-wireless.powersave 2 \
        802-11-wireless-security.key-mgmt wpa-psk \
        802-11-wireless-security.proto rsn \
        802-11-wireless-security.pairwise ccmp \
        802-11-wireless-security.group ccmp \
        802-11-wireless-security.pmf 1 \
        802-11-wireless-security.psk "$PASSWORD" \
        ipv4.method shared \
        ipv4.addresses "$AP_CIDR" \
        ipv6.method disabled

    configure_dnsmasq_shared
    echo -e "${GREEN}Hotspot profile '$HOTSPOT_NAME' configured (Channel $CHANNEL, WPA2-PSK/CCMP, IP $AP_IP).${NC}"
}

print_status() {
    local ip_addr
    ip_addr=$(ip -4 addr show "$IFACE" 2>/dev/null | grep -oP '(?<=inet\s)\d+(\.\d+){3}' | head -n 1)
    local current_conn
    current_conn=$(nmcli -t -f GENERAL.CONNECTION device show "$IFACE" 2>/dev/null | cut -d: -f2-)

    echo "====================================="
    if [ "$current_conn" == "$HOTSPOT_NAME" ]; then
        echo -e "Status:  ${GREEN}HOTSPOT ENABLED${NC}"
        echo "SSID:    $SSID"
        echo "Pass:    $PASSWORD"
        echo "Channel: $CHANNEL (2.4 GHz, WPA2-PSK AES/CCMP)"
        echo -e "IP:      ${BLUE}${ip_addr:-$AP_IP}${NC}"
        echo -e "Domain:  ${BLUE}http://agrisentinel.local:8000${NC}"
    else
        echo -e "Status:  ${YELLOW}HOTSPOT DISABLED${NC} (Normal Wi-Fi mode)"
        echo "Current Network: ${current_conn:-Disconnected}"
        echo -e "IP:      ${BLUE}${ip_addr:-Unknown}${NC}"
        echo -e "Domain:  ${BLUE}http://agrisentinel.local:8000${NC}"
    fi
    echo "====================================="
}

enable_hotspot() {
    ensure_hotspot_profile
    echo -e "${BLUE}Activating hotspot on $IFACE (default priority 999)...${NC}"
    sudo nmcli connection modify "$HOTSPOT_NAME" autoconnect yes connection.autoconnect-priority 999
    sudo nmcli connection up "$HOTSPOT_NAME"
    echo -e "${GREEN}Hotspot activated successfully.${NC}"
    echo ""

    sudo systemctl enable avahi-daemon &>/dev/null || true
    sudo systemctl start avahi-daemon &>/dev/null || true

    print_status
}

install_default() {
    enable_hotspot
    local script_dir
    script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
    local repo_dir
    repo_dir="$(dirname "$script_dir")"
    if [ -f "$repo_dir/agrisentinel-hotspot.service" ]; then
        sudo cp "$repo_dir/agrisentinel-hotspot.service" /etc/systemd/system/agrisentinel-hotspot.service
        sudo systemctl daemon-reload
        sudo systemctl enable agrisentinel-hotspot.service
        echo -e "${GREEN}Enabled agrisentinel-hotspot.service so AP mode always starts on boot.${NC}"
    fi
}

install_fallback() {
    ensure_hotspot_profile
    # Lower priority (-10) than saved Wi-Fi networks (0 or 100), so NM joins known Wi-Fi first
    # and automatically falls back to AgriSentinel-Hotspot when no known Wi-Fi is in range.
    sudo nmcli connection modify "$HOTSPOT_NAME" autoconnect yes connection.autoconnect-priority -10
    sudo systemctl enable avahi-daemon &>/dev/null || true
    sudo systemctl start avahi-daemon &>/dev/null || true
    echo -e "${GREEN}Autonomous hotspot fallback configured (autoconnect=yes, priority=-10).${NC}"
    print_status
}

disable_hotspot() {
    ensure_hotspot_profile
    echo -e "${BLUE}Disabling hotspot and falling back to known Wi-Fi...${NC}"
    sudo nmcli connection modify "$HOTSPOT_NAME" autoconnect no
    sudo nmcli connection down "$HOTSPOT_NAME" || true
    sudo nmcli device wifi rescan || true
    echo -e "${GREEN}Hotspot disabled.${NC}"
    echo ""
    print_status
}

ACTION=""
for arg in "$@"; do
    case "$arg" in
        enable|disable|status|install-fallback|install-default)
            ACTION="$arg"
            ;;
        --channel=*)
            CHANNEL="${arg#*=}"
            ;;
        --ssid=*)
            SSID="${arg#*=}"
            ;;
        --pass=*)
            PASSWORD="${arg#*=}"
            ;;
        *)
            echo "Unknown argument: $arg"
            echo "Usage: $0 {enable|disable|install-default|install-fallback|status} [--channel=1..11] [--ssid=NAME] [--pass=PSK]"
            exit 1
            ;;
    esac
done

check_nmcli

case "$ACTION" in
    enable)
        enable_hotspot
        ;;
    disable)
        disable_hotspot
        ;;
    install-default)
        install_default
        ;;
    install-fallback)
        install_fallback
        ;;
    status)
        print_status
        ;;
    *)
        echo "Usage: $0 {enable|disable|install-default|install-fallback|status} [--channel=1..11] [--ssid=NAME] [--pass=PSK]"
        exit 1
        ;;
esac
