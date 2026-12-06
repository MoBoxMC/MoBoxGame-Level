package org.moboxmc.MoBoxGame.Level.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单个等级奖励配置。
 */
public final class RewardDefinition {
    private final int level;
    private final boolean enabled;
    private final String name;
    private final String messageKey;
    private final List<String> commands;

    private RewardDefinition(int level,boolean enabled,String name,String messageKey,List<String> commands) {
        this.level = level;
        this.enabled = enabled;
        this.name = name;
        this.messageKey = messageKey;
        this.commands = commands;
    }

    public static Map<Integer,RewardDefinition> loadAll(Config config) {
        Map<Integer,RewardDefinition> result = new LinkedHashMap<Integer,RewardDefinition>();
        Config definitions = config.getSection("rewards.definitions");
        for (Map.Entry<String,Object> entry : definitions.asMap().entrySet()) {
            int level;
            try {
                level = Integer.parseInt(entry.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (level < 1) {
                continue;
            }
            Config section = definitions.getSection(entry.getKey());
            String name = section.getString("name","Lv." + level + " 奖励");
            String messageKey = section.getString("message-key","reward.claimed");
            List<String> commands = Collections.unmodifiableList(
                    new ArrayList<String>(section.getStringList("commands")));
            result.put(level,new RewardDefinition(level,
                    section.getBoolean("enabled",false),
                    name,
                    messageKey,
                    commands));
        }
        return Collections.unmodifiableMap(result);
    }

    public int getLevel() {
        return level;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getName() {
        return name;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public List<String> getCommands() {
        return commands;
    }
}