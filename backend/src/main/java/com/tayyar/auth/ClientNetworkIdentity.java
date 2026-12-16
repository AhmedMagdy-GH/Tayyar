package com.tayyar.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

@Component
class ClientNetworkIdentity {
    private static final Pattern IPV4 = Pattern.compile("(?:0|[1-9][0-9]{0,2})(?:\\.(?:0|[1-9][0-9]{0,2})){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f:.]+");

    private final List<IpAddressMatcher> trustedPeers;
    private final boolean proxyRequired;

    ClientNetworkIdentity(
            @Value("${tayyar.identity.trusted-proxy-cidrs:}") String cidrs,
            @Value("${tayyar.identity.trusted-proxy-required:false}") boolean proxyRequired) {
        this.proxyRequired = proxyRequired;
        this.trustedPeers = cidrs.isBlank() ? List.of() : Arrays.stream(cidrs.split(",", -1))
                .map(String::strip).map(ClientNetworkIdentity::trustedCidr).toList();
        if (proxyRequired && trustedPeers.isEmpty())
            throw new IllegalArgumentException("Production authentication requires explicit trusted ALB subnet CIDRs");
    }

    String address(HttpServletRequest request) {
        String peer = numericAddress(request.getRemoteAddr());
        if (peer == null) throw invalidIngress();
        if (trustedPeers.stream().noneMatch(matcher -> matcher.matches(peer))) {
            if (proxyRequired) throw invalidIngress();
            return peer;
        }

        var headers = request.getHeaders("X-Forwarded-For");
        if (headers == null || !headers.hasMoreElements()) throw invalidIngress();
        String chain = headers.nextElement();
        if (headers.hasMoreElements()) throw invalidIngress();
        // In single-ALB append mode only the rightmost entry is supplied by the trusted peer.
        String client = numericAddress(chain.substring(chain.lastIndexOf(',') + 1).strip());
        if (client == null) throw invalidIngress();
        return client;
    }

    private static IpAddressMatcher trustedCidr(String cidr) {
        String[] parts = cidr.split("/", -1);
        if (parts.length != 2 || !parts[1].matches("[1-9][0-9]{0,2}") || numericAddress(parts[0]) == null)
            throw new IllegalArgumentException("Trusted proxy entries must be explicit, non-global IP subnet CIDRs");
        return new IpAddressMatcher(cidr);
    }

    private static String numericAddress(String value) {
        if (value == null || value.length() > 45) return null;
        boolean ipv6 = value.indexOf(':') >= 0;
        if (!(ipv6 ? IPV6 : IPV4).matcher(value).matches()) return null;
        try {
            if (ipv6) return InetAddress.getByName(value).getHostAddress();
            var octets = value.split("[.]");
            byte[] literal = new byte[4];
            for (int i = 0; i < literal.length; i++) {
                int number = Integer.parseInt(octets[i]);
                if (number > 255) return null;
                literal[i] = (byte) number;
            }
            return InetAddress.getByAddress(literal).getHostAddress();
        } catch (UnknownHostException invalidIp) {
            return null;
        }
    }

    private static IdentityException invalidIngress() {
        return new IdentityException(HttpStatus.FORBIDDEN, "INVALID_INGRESS", "Request did not arrive through the trusted ingress");
    }
}
