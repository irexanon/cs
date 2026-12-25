package com.silospace.engine.proxy;

import android.net.VpnService;

/**
 * Host-side VpnService declaration required so that a sandboxed app which
 * itself uses a VPN can establish it through the host package
 * (see VpnCommonProxy, which rewrites the VPN config user to this class).
 *
 * CloneSpace itself does not run a VPN: cloned apps share the host network
 * directly. The previous upstream "route traffic through VPN" mode only
 * captured packets into a TUN interface without forwarding them, so it was
 * removed along with its startup permission request and settings toggle.
 */
public class ProxyVpnService extends VpnService {
}
