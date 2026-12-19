package org.moboxmc.MoBoxGame.Signin.Config;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Signin.TestFixtures;
import org.yaml.snakeyaml.Yaml;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ResourceConfigTest {

    @Test
    public void pluginDescriptorDeclaresCommandsPermissionsAndFrameworkDependencies() throws Exception {
        @SuppressWarnings("unchecked")
        Map<String,Object> plugin = (Map<String,Object>) new Yaml().load(
                TestFixtures.resourceText("plugin.yml"));
        assertEquals("MoBoxGame-Signin",plugin.get("name"));
        assertEquals("org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin",plugin.get("main"));
        assertEquals("0.1.1",plugin.get("version"));
        assertEquals("1.13",plugin.get("api-version"));
        @SuppressWarnings("unchecked")
        List<String> softdepend = (List<String>) plugin.get("softdepend");
        assertTrue(softdepend.contains("MoBoxGame-Lib"));
        assertTrue(softdepend.contains("MoBoxGame-Menu"));
        assertFalse(plugin.containsKey("depend"));

        @SuppressWarnings("unchecked")
        Map<String,Object> commands = (Map<String,Object>) plugin.get("commands");
        @SuppressWarnings("unchecked")
        Map<String,Object> signin = (Map<String,Object>) commands.get("signin");
        @SuppressWarnings("unchecked")
        List<String> aliases = (List<String>) signin.get("aliases");
        assertTrue(aliases.contains("qd"));
        assertNotNull(commands.get("signinadmin"));

        @SuppressWarnings("unchecked")
        Map<String,Object> permissions = (Map<String,Object>) plugin.get("permissions");
        @SuppressWarnings("unchecked")
        Map<String,Object> use = (Map<String,Object>) permissions.get("moboxgame.signin.use");
        @SuppressWarnings("unchecked")
        Map<String,Object> admin = (Map<String,Object>) permissions.get("moboxgame.signin.admin");
        assertEquals(Boolean.TRUE,use.get("default"));
        assertEquals("op",admin.get("default"));
        @SuppressWarnings("unchecked")
        Map<String,Object> children = (Map<String,Object>) admin.get("children");
        assertEquals(Boolean.TRUE,children.get("moboxgame.signin.admin.reload"));
        assertEquals(Boolean.TRUE,children.get("moboxgame.signin.admin.reset"));
        assertEquals(Boolean.TRUE,children.get("moboxgame.signin.admin.status"));
        assertNotNull(permissions.get("moboxgame.signin.admin.reload"));
        assertNotNull(permissions.get("moboxgame.signin.admin.reset"));
        assertNotNull(permissions.get("moboxgame.signin.admin.status"));
    }

    @Test
    public void defaultConfigLoadsExpectedRulesAndGui() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        assertEquals(1,settings.getConfigVersion());
        assertEquals("messages.yml",settings.getMessagesFile());
        assertEquals("data/signin.db",settings.getDatabasePath());
        assertEquals(5000,settings.getBusyTimeoutMillis());
        assertEquals(512,settings.getQueueCapacity());
        assertEquals(5000,settings.getShutdownTimeoutMillis());
        assertEquals("Asia/Shanghai",settings.getTimeZone().getId());
        assertEquals(LocalTime.of(0,0),settings.getResetTime());
        assertEquals(7,settings.getRewards().getCycleLength());
        assertTrue(settings.getRewards().isBaseEnabled());
        assertEquals(7,settings.getRewards().getCycleRewards().size());
        assertEquals(3,settings.getRewards().getEnabledMilestoneDays().size());
        assertEquals(54,settings.getGui().getSize());
        assertEquals(49,settings.getGui().getClaimSlot());
        assertEquals(45,settings.getGui().getBackSlot());
        assertEquals("STAINED_GLASS_PANE",settings.getGui().getFillerMaterialName());
        assertEquals(7,settings.getGui().getFillerData());
        assertEquals(7,settings.getGui().getCycleSlots().size());
        assertEquals(3,settings.getGui().getMilestoneSlots().size());
        assertEquals("BREAD",settings.getRewards().getBase().getItems().get(0).getMaterial().name());
        assertEquals("CHEST",settings.getRewards().getBase().getIconMaterialName());
    }

    @Test
    public void commentsAndUnknownKeysArePreserved() throws Exception {
        String configText = TestFixtures.resourceText("moboxgame/signin/config.yml");
        assertTrue(configText.contains("# MoBoxGame-Signin 配置文件"));
        assertTrue(configText.contains("修改后需要重启服务器"));
        assertTrue(configText.contains("economy-commands"));
        String messageText = TestFixtures.resourceText("moboxgame/signin/messages.yml");
        assertTrue(messageText.contains("# MoBoxGame-Signin 消息文件"));
        assertTrue(messageText.contains("gui:"));

        String withUnknown = configText + "\nunknown-top-level: \"keep-me\"\n";
        Path file = TestFixtures.writeTempFile("signin-unknown-",withUnknown);
        try {
            ConfigLoader.loadSettings(ConfigLoader.loadYaml(file));
            assertEquals(withUnknown,new String(Files.readAllBytes(file),StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void futureVersionAndUnsafePathsAreRejected() throws Exception {
        String configText = TestFixtures.resourceText("moboxgame/signin/config.yml");
        assertConfigRejected(configText.replace("config-version: 1","config-version: 2"),
                "config-version");
        assertConfigRejected(configText.replace("path: \"data/signin.db\"","path: \"../evil.db\""),
                "database.path");
        assertConfigRejected(configText.replace("path: \"data/signin.db\"","path: \"C:/evil.db\""),
                "database.path");
        assertConfigRejected(configText.replace("file: \"messages.yml\"","file: \"../messages.yml\""),
                "messages.file");
    }

    @Test
    public void invalidGuiSizeAndCycleSlotsAreRejected() throws Exception {
        String configText = TestFixtures.resourceText("moboxgame/signin/config.yml");
        assertConfigRejected(configText.replace("size: 54","size: 36"),"gui.size");
        assertConfigRejected(configText.replace("back-button: 45","back-button: 49"),"gui.slots.back-button");
        assertConfigRejected(configText.replace("cycle: [10, 11, 12, 13, 14, 15, 16]",
                "cycle: [10, 11]"),"gui.slots.cycle");
    }

    @Test
    public void pathsResolveOnlyInsideDataDirectory() {
        Path root = Paths.get("plugins","MoBoxGame-Signin");
        Path resolved = ConfigLoader.resolveInside(root,"data/signin.db","database.path");
        assertTrue(resolved.endsWith(Paths.get("data","signin.db")));
        try {
            ConfigLoader.resolveInside(root,"../outside.db","database.path");
            fail("escaping path should be rejected");
        } catch (ConfigException expected) {
            assertTrue(expected.getMessage().contains("database.path"));
        }
    }

    private static void assertConfigRejected(String text,String expectedMessage) {
        try {
            ConfigLoader.loadSettings(TestFixtures.yaml(text));
            fail("配置应被拒绝：" + expectedMessage);
        } catch (ConfigException expected) {
            assertTrue(expected.getMessage().contains(expectedMessage));
        }
    }
}