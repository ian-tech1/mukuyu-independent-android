package com.mukuyujuniorschool.independent;
import org.junit.Test;
import static org.junit.Assert.*;
public class SyncManagerTest {
    @Test public void lastWriteWins() {
        assertTrue(SyncManager.remoteWins(100, "a", 200, "b"));
        assertFalse(SyncManager.remoteWins(200, "a", 100, "b"));
        assertTrue(SyncManager.remoteWins(100, "a", 100, "b")); // tie: deviceId
        assertFalse(SyncManager.remoteWins(100, "b", 100, "a"));
        assertFalse(SyncManager.remoteWins(100, "a", 100, "a")); // same record
    }

    @Test public void emailValidation() {
        assertEquals("", SyncManager.validateEmail(" Teacher@School.CO.ke "));
        assertEquals("teacher@school.co.ke", SyncManager.normalizeEmail(" Teacher@School.CO.ke "));
        assertFalse(SyncManager.validateEmail("").isEmpty());
        assertFalse(SyncManager.validateEmail("not-an-email").isEmpty());
        assertFalse(SyncManager.validateEmail("a@b").isEmpty());
    }
    @Test public void passwordValidation() {
        assertEquals("", SyncManager.validatePassword("secret1"));
        assertFalse(SyncManager.validatePassword("").isEmpty());
        assertFalse(SyncManager.validatePassword("12345").isEmpty());
    }
    @Test public void inviteValidation() {
        assertEquals("", SyncManager.validateInvite("a1b2c3d4"));
        assertFalse(SyncManager.validateInvite("").isEmpty());
        assertFalse(SyncManager.validateInvite("SHORT").isEmpty());
        assertFalse(SyncManager.validateInvite("A1B2-C3D4").isEmpty());
    }
    @Test public void friendlyErrors() {
        assertTrue(SyncManager.friendlyError(400,
            "{\"msg\":\"Invalid login credentials\"}").contains("Wrong email or password"));
        assertTrue(SyncManager.friendlyError(400,
            "{\"msg\":\"Email not confirmed\"}").contains("not confirmed"));
        assertTrue(SyncManager.friendlyError(400,
            "{\"message\":\"Invalid invite code\"}").contains("invite code"));
        assertTrue(SyncManager.friendlyError(401,"{}").contains("Sign in again"));
        assertTrue(SyncManager.friendlyError(429,"{}").contains("Too many"));
        assertFalse(SyncManager.friendlyError(400,"{\"msg\":\"x\"}").contains("HTTP"));
    }
}
