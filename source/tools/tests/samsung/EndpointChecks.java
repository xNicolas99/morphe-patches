package org.ungoogled.samsungnotes.account;

public final class EndpointChecks {
    public static void main(String[] args) {
        assert AccountEndpoints.trusted("https://account.samsung.com/mobile");
        assert AccountEndpoints.server("us-auth2.samsungosp.com/").equals("https://us-auth2.samsungosp.com");
        assert !AccountEndpoints.trusted("http://account.samsung.com");
        for (String invalid : new String[]{null, "", "https://example.org", "test://account.samsung.com",
                "https://account.samsung.com.example.org", "https://user@account.samsung.com",
                "https://account.samsung.com:80", "file:///example", "https://bad host"}) {
            assert !AccountEndpoints.trusted(invalid);
            assert AccountEndpoints.server(invalid) == null;
        }
        assert AccountEndpoints.server("https://account.samsung.com/?query") == null;
        System.out.println("Account origin checks passed");
    }
}
