package org.ungoogled.samsungnotes.account;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** A renewal that is still under way when the user signs out must not sign them in again. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class AccountStoreTest {
    private static AccountStore.Token token(String user, String name) {
        AccountStore.Token t = new AccountStore.Token();
        t.userId = user;
        t.accessToken = "access-" + name;
        t.refreshToken = "refresh-" + name;
        return t;
    }

    @Test
    public void aLateRenewalIsDropped() {
        AccountStore store = AccountStore.get(RuntimeEnvironment.getApplication());
        store.save(token("u1", "1"));
        assertTrue(store.renewed(token(null, "2"), "refresh-1"));
        assertEquals("access-2", store.accessToken());
        store.clear();
        assertFalse(store.renewed(token(null, "3"), "refresh-2"));
        assertFalse(store.signedInAgain(token("u1", "3")));
        assertFalse(store.signedIn());
        assertNull(store.accessToken());
        store.save(token("u2", "4"));
        assertFalse(store.renewed(token("u1", "5"), "refresh-2"));
        assertFalse(store.signedInAgain(token("u1", "5")));
        assertEquals("access-4", store.accessToken());
    }
}
