package org.moboxmc.MoBoxGame.Level.config;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.MapConfig;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 等级奖励配置解析测试。
 */
public class RewardDefinitionTest {
    @Test
    public void loadsDefinitionsFromNestedConfig() {
        Map<String,Object> reward = new LinkedHashMap<String,Object>();
        reward.put("enabled",Boolean.TRUE);
        reward.put("name","五级礼包");
        reward.put("message-key","reward.claimed");
        reward.put("commands",Arrays.asList("give {player} diamond 3"));
        Map<String,Object> definitions = new LinkedHashMap<String,Object>();
        definitions.put("5",reward);
        Map<String,Object> root = new LinkedHashMap<String,Object>();
        Map<String,Object> rewards = new LinkedHashMap<String,Object>();
        rewards.put("definitions",definitions);
        root.put("rewards",rewards);

        Map<Integer,RewardDefinition> loaded = RewardDefinition.loadAll(new MapConfig(root));
        RewardDefinition definition = loaded.get(5);
        assertEquals(5,definition.getLevel());
        assertTrue(definition.isEnabled());
        assertEquals("五级礼包",definition.getName());
        assertEquals("give {player} diamond 3",definition.getCommands().get(0));
    }

    @Test
    public void ignoresInvalidDefinitionKeys() {
        Map<String,Object> reward = new LinkedHashMap<String,Object>();
        reward.put("enabled",Boolean.FALSE);
        Map<String,Object> definitions = new LinkedHashMap<String,Object>();
        definitions.put("abc",reward);
        definitions.put("-1",reward);
        definitions.put("10",reward);
        Map<String,Object> rewards = new LinkedHashMap<String,Object>();
        rewards.put("definitions",definitions);
        Map<String,Object> root = new LinkedHashMap<String,Object>();
        root.put("rewards",rewards);

        Map<Integer,RewardDefinition> loaded = RewardDefinition.loadAll(new MapConfig(root));
        assertEquals(1,loaded.size());
        assertFalse(loaded.get(10).isEnabled());
    }
}