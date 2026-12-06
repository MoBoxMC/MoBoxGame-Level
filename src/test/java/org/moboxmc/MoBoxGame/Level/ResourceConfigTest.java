package org.moboxmc.MoBoxGame.Level;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Level.Config.LevelPermissions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 内置资源与插件描述文件测试。
 */
public class ResourceConfigTest {
    @Test
    @SuppressWarnings("unchecked")
    public void pluginDescriptorIsUsable() {
        Map<String,Object> root = load("plugin.yml");
        assertEquals("MoBoxGame-Level",root.get("name"));
        assertEquals("org.moboxmc.MoBoxGame.Level.MoBoxGameLevel",root.get("main"));
        Map<String,Object> commands = (Map<String,Object>) root.get("commands");
        Map<String,Object> permissions = (Map<String,Object>) root.get("permissions");
        List<?> depend = (List<?>) root.get("depend");
        assertNotNull(commands);
        assertNotNull(permissions);
        assertNotNull(depend);
        assertTrue(depend.contains("MoBoxGame-Lib"));
        assertTrue(permissions.containsKey(LevelPermissions.ADMIN));
        assertTrue(permissions.containsKey(LevelPermissions.POINTS_OTHER));
    }

    @Test
    public void defaultConfigAndMessagesAreValidYaml() {
        Map<String,Object> config = load("moboxgame/level/config.yml");
        Map<String,Object> messages = load("moboxgame/level/messages.yml");
        assertEquals(1,config.get("config-version"));
        assertFalse(config.containsKey("server-id"));
        assertNotNull(config.get("database"));
        assertNotNull(config.get("rewards"));
        assertEquals("&b[MoBoxGame] &r",messages.get("prefix"));
        assertNotNull(messages.get("admin"));
        assertTrue(messages.get("admin") instanceof Map);
    }

    @SuppressWarnings("unchecked")
    private Map<String,Object> load(String resource) {
        InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        assertNotNull("缺少资源：" + resource,input);
        try {
            Object loaded = new Yaml(new SafeConstructor()).load(input);
            assertNotNull(loaded);
            return (Map<String,Object>) loaded;
        } finally {
            try {
                input.close();
            } catch (Exception ignored) {
                //测试资源关闭失败不影响断言
            }
        }
    }
}