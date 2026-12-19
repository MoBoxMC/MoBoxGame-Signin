package org.moboxmc.MoBoxGame.Signin.Integration;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class UnavailableSigninMenuBridgeTest {
    @Test
    public void unavailableBridgeNeverReportsSuccess() {
        UnavailableSigninMenuBridge bridge = new UnavailableSigninMenuBridge("MenuApi 不可用");
        assertFalse(bridge.isAvailable());
        assertFalse(bridge.open(null,Collections.<String,Object>emptyMap()));
        assertFalse(bridge.isOpen(null));
        assertFalse(bridge.reloadProvider());
        assertEquals("MenuApi 不可用",bridge.getUnavailableReason());
    }

    @Test
    public void unavailableBridgeUsesExplicitFallbackReason() {
        UnavailableSigninMenuBridge bridge = new UnavailableSigninMenuBridge("");
        assertFalse(bridge.isAvailable());
        assertEquals("MoBoxGame-Menu 未安装、未启用或 MenuApi 不兼容",bridge.getUnavailableReason());
    }
}