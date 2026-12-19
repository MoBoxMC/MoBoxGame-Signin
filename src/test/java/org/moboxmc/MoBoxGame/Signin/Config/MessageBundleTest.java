package org.moboxmc.MoBoxGame.Signin.Config;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Signin.Integration.RuntimeBridge;
import org.moboxmc.MoBoxGame.Signin.TestFixtures;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MessageBundleTest {
    private static final String[] REQUIRED_KEYS = new String[]{
            "prefix",
            "general.player-only","general.no-permission","general.player-not-found",
            "general.database-busy","general.database-error","general.internal-error",
            "general.reload-success","general.reload-failed","general.reload-note",
            "general.unknown-subcommand",
            "menu.unavailable","menu.permission","menu.open-failed","menu.refresh-failed",
            "menu.invalid-session","menu.expired",
            "command.usage","command.admin-usage","command.viewing-other",
            "player.already-signed","player.claim-success","player.claim-busy",
            "player.claim-delivery-warning","player.view-only",
            "reward.daily","reward.streak","reward.milestone",
            "reward.summary.item","reward.summary.commands","reward.summary.economy-commands",
            "reward.summary.separator","reward.summary.none",
            "admin.reset-success","admin.reset-empty",
            "admin.status.ready-yes","admin.status.ready-no","admin.status.today-signed",
            "admin.status.today-unsigned","admin.status.never-signed",
            "admin.status.database-header","admin.status.database-line","admin.status.stats-line",
            "admin.status.player-header","admin.status.player-line","admin.status.claim-line",
            "gui.title","gui.status.today-signed","gui.status.today-unsigned",
            "gui.status.item-name","gui.status.lore",
            "gui.streak.item-name","gui.streak.lore",
            "gui.total.item-name","gui.total.lore",
            "gui.base.item-name","gui.base.empty-name","gui.base.claimed-lore",
            "gui.base.claimable-lore","gui.base.locked-lore",
            "gui.cycle.item-name","gui.cycle.empty-name","gui.cycle.claimed-lore",
            "gui.cycle.claimable-lore","gui.cycle.locked-lore","gui.cycle.empty-lore",
            "gui.milestone.item-name","gui.milestone.claimed-lore","gui.milestone.claimable-lore",
            "gui.milestone.locked-lore","gui.milestone.pending-next-lore",
            "gui.claim-button.claimable-name","gui.claim-button.claimable-lore",
            "gui.claim-button.claimed-name","gui.claim-button.claimed-lore",
            "gui.claim-button.view-only-name","gui.claim-button.view-only-lore",
            "gui.back-button.name","gui.back-button.lore"
    };

    @Test
    public void defaultMessagesContainAllRequiredKeys() throws Exception {
        Path file = TestFixtures.writeTempFile("signin-messages-",
                TestFixtures.resourceText("moboxgame/signin/messages.yml"));
        try {
            MessageBundle bundle = MessageBundle.load(file);
            assertEquals("§b[墨盒次元] §r",bundle.getPrefix(null));
            for (int i = 0; i < REQUIRED_KEYS.length; i++) {
                assertTrue("缺少消息键：" + REQUIRED_KEYS[i],bundle.contains(REQUIRED_KEYS[i]));
            }
            List<String> usage = bundle.getList("command.admin-usage",Collections.<String,Object>emptyMap());
            assertEquals(4,usage.size());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void namedPlaceholdersAndColorsAreApplied() throws Exception {
        Path file = TestFixtures.writeTempFile("signin-messages-",
                TestFixtures.resourceText("moboxgame/signin/messages.yml"));
        try {
            MessageBundle bundle = MessageBundle.load(file);
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("streak","3");
            placeholders.put("total","9");
            String text = bundle.get("player.already-signed",placeholders);
            assertTrue(text.contains("§e"));
            assertTrue(text.contains("3"));
            assertTrue(text.contains("9"));
            assertEquals("§aAlice + {missing}",bundle.formatRaw("&a{player} + {missing}",
                    Collections.singletonMap("player","Alice")));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void optionalLibGlobalPrefixOverridesLocalPrefix() throws Exception {
        Path file = TestFixtures.writeTempFile("signin-messages-",
                TestFixtures.resourceText("moboxgame/signin/messages.yml"));
        try {
            MessageBundle bundle = MessageBundle.load(file);
            RuntimeBridge bridge = new FakeBridge("&d[测试前缀] &r");
            assertEquals("§d[测试前缀] §r",bundle.getPrefix(bridge));
            assertEquals("§b[墨盒次元] §r",bundle.getPrefix(new FakeBridge("")));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static final class FakeBridge implements RuntimeBridge {
        private final String prefix;

        private FakeBridge(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }

        @Override
        public void error(String message) {
        }

        @Override
        public void error(String message,Throwable throwable) {
        }

        @Override
        public String getGlobalPrefix() {
            return prefix;
        }

        @Override
        public boolean isLibAvailable() {
            return true;
        }
    }
}