package com.tayyar.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClientNetworkIdentityTests {
    private final ClientNetworkIdentity production = new ClientNetworkIdentity("10.10.4.0/24,2001:db8:10::/64", true);

    @Test
    void usesTheAlbAppendedAddressAndKeepsClientBucketsSeparate() {
        assertThat(production.address(request("10.10.4.11", "203.0.113.25, 198.51.100.7")))
                .isEqualTo("198.51.100.7");
        assertThat(production.address(request("10.10.4.12", "198.51.100.8")))
                .isEqualTo("198.51.100.8");
        assertThat(production.address(request("2001:db8:10::c", "2001:db8:0:0:0:0:0:1")))
                .isEqualTo(production.address(request("10.10.4.12", "2001:db8::1")));
    }

    @Test
    void restrictsDirectAccessInProductionAndIgnoresHeadersInLocalMode() {
        var direct = request("10.10.5.11", "198.51.100.7");
        assertThatThrownBy(() -> production.address(direct))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("trusted ingress");
        assertThat(new ClientNetworkIdentity("", false).address(direct)).isEqualTo("10.10.5.11");
    }

    @Test
    void rejectsMissingAmbiguousOrNonLiteralClientAddresses() {
        for (String[] header : new String[][] {
                {}, {"198.51.100.7", "198.51.100.8"}, {"198.51.100.7,"},
                {"host.example"}, {"999.51.100.7"}, {"[2001:db8::1]:443"}, {"198.51.100.7:443"}
        }) {
            assertThatThrownBy(() -> production.address(request("10.10.4.11", header)))
                    .isInstanceOf(IdentityException.class);
        }
    }

    @Test
    void rejectsMissingOrGlobalTrustConfiguration() {
        assertThatThrownBy(() -> new ClientNetworkIdentity("", true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClientNetworkIdentity("0.0.0.0/0", true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClientNetworkIdentity("10.10.4.0/33", true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClientNetworkIdentity("ingress.example/24", true)).isInstanceOf(IllegalArgumentException.class);
    }

    private MockHttpServletRequest request(String peer, String... forwardingHeaders) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(peer);
        for (String value : forwardingHeaders) request.addHeader("X-Forwarded-For", value);
        return request;
    }
}
