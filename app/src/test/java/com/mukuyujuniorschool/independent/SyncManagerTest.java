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
}
