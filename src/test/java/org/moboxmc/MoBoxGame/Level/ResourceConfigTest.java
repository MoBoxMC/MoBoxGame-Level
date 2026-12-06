package org.moboxmc.MoBoxGame.Level;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Level.Config.LevelPermissions;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfigService;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 内置资源与插件描述文件测试。
 */
public class ResourceConfigTest {
    @Test
    public void pluginDescriptorIsUsable() throws Exception {
        YamlConfig plugin = new YamlConfig(resourcePath("plugin.yml"));
        assertEquals("MoBoxGame-Level",plugin.getString("name",""));
        assertEquals("org.moboxmc.MoBoxGame.Level.MoBoxGameLevel",plugin.getString("main",""));
        assertTrue(plugin.getStringList("depend").contains("MoBoxGame-Lib"));
        assertTrue(plugin.getSection("commands").contains("points"));
        assertTrue(plugin.getSection("commands").contains("level"));
        assertTrue(plugin.getSection("commands").contains("leveladmin"));
        assertTrue(plugin.getSection("permissions").asMap().containsKey(LevelPermissions.ADMIN));
        assertTrue(plugin.getSection("permissions").asMap().containsKey(LevelPermissions.POINTS_OTHER));
    }

    @Test
    public void defaultConfigAndMessagesAreUsableThroughLibService() throws Exception {
        Path dataDirectory = Files.createTempDirectory("moboxgame-level-config-");
        try {
            YamlConfigService service = new YamlConfigService(dataDirectory,
                    "moboxgame/level/config.yml","moboxgame/level/messages.yml");
            Config config = service.getConfig();
            Config messages = service.getMessages();
            assertEquals(1,config.getInt("config-version",-1));
            assertFalse(config.contains("server-id"));
            assertTrue(config.contains("database"));
            assertTrue(config.contains("rewards"));
            assertEquals("&b[MoBoxGame] &r",messages.getString("prefix",""));
            assertTrue(messages.contains("admin"));
            assertTrue(messages.contains("level.claim-none"));
        } finally {
            deleteIfExists(dataDirectory.resolve("config.yml"));
            deleteIfExists(dataDirectory.resolve("messages.yml"));
            deleteIfExists(dataDirectory);
        }
    }

    private Path resourcePath(String resource) throws Exception {
        URL url = getClass().getClassLoader().getResource(resource);
        assertNotNull("缺少资源：" + resource,url);
        return Paths.get(url.toURI());
    }

    private void deleteIfExists(Path path) throws Exception {
        if (path != null) {
            Files.deleteIfExists(path);
        }
    }
}
