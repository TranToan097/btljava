package com.fruitvending.service;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * Tim dia chi IP LAN tot nhat cua Laptop de dien thoai quet QR ket noi Wi-Fi.
 */
public final class NetworkUtil {
    private NetworkUtil() {
    }

    public static String resolveBestLanIp() {
        List<Candidate> candidates = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface nif : Collections.list(interfaces)) {
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) {
                    continue;
                }
                String name = (nif.getDisplayName() + " " + nif.getName()).toLowerCase();
                boolean looksVirtual = name.contains("vmware") || name.contains("virtualbox")
                        || name.contains("vethernet") || name.contains("hyper-v")
                        || name.contains("wsl") || name.contains("docker")
                        || name.contains("tailscale") || name.contains("zerotier");

                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address ipv4 && !ipv4.isLoopbackAddress() && !ipv4.isLinkLocalAddress()) {
                        int score = 0;
                        String ip = ipv4.getHostAddress();
                        if (!looksVirtual) score += 100;
                        if (name.contains("wi-fi") || name.contains("wifi") || name.contains("wlan")) score += 40;
                        if (ip.startsWith("192.168.")) score += 30;
                        else if (ip.startsWith("10.")) score += 20;
                        else if (ip.startsWith("172.")) score += 10;
                        candidates.add(new Candidate(ip, score));
                    }
                }
            }
        } catch (Exception ignored) {
        }

        return candidates.stream()
                .sorted((a, b) -> Integer.compare(b.score(), a.score()))
                .map(Candidate::ip)
                .findFirst()
                .orElse("127.0.0.1");
    }

    public static String buildMobileUrl(int port) {
        return "http://" + resolveBestLanIp() + ":" + port + "/mobile";
    }

    public static String buildKioskUrl(int port) {
        return "http://localhost:" + port + "/kiosk";
    }

    private record Candidate(String ip, int score) {
    }
}
