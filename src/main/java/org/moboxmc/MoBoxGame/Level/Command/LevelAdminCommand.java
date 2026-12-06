package org.moboxmc.MoBoxGame.Level.Command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Level.Config.LevelPermissions;
import org.moboxmc.MoBoxGame.Level.MoBoxGameLevel;
import org.moboxmc.MoBoxGame.Level.API.PointAccount;
import org.moboxmc.MoBoxGame.Level.API.PointChangeResult;
import org.moboxmc.MoBoxGame.Level.API.PointChangeStatus;
import org.moboxmc.MoBoxGame.Level.API.PointsException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * /leveladmin 管理命令。
 */
@SuppressWarnings("deprecation")
public final class LevelAdminCommand implements CommandExecutor, TabCompleter {
    private final MoBoxGameLevel plugin;

    public LevelAdminCommand(MoBoxGameLevel plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (!sender.hasPermission(LevelPermissions.ADMIN)) {
            plugin.send(sender,"general.no-permission");
            return true;
        }
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            sendUsage(sender);
            return true;
        }
        String subcommand = args[0].toLowerCase();
        if ("reload".equals(subcommand)) {
            reload(sender);
            return true;
        }
        if ("resetreward".equals(subcommand)) {
            resetReward(sender,args);
            return true;
        }
        if ("add".equals(subcommand) || "take".equals(subcommand) || "set".equals(subcommand)) {
            change(sender,subcommand,args);
            return true;
        }
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        placeholders.put("value",args[0]);
        plugin.send(sender,"general.unknown-subcommand",placeholders);
        sendUsage(sender);
        return true;
    }

    private void change(CommandSender sender,String subcommand,String[] args) {
        if (args.length < 3) {
            sendUsage(sender);
            return;
        }
        long value = parseNumber(sender,args[2]);
        if (value < 0L || ("add".equals(subcommand) && value == 0L) || ("take".equals(subcommand) && value == 0L)) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("value",args[2]);
            plugin.send(sender,"general.invalid-number",placeholders);
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        UUID playerId = target.getUniqueId();
        String playerName = target.getName() == null ? args[1] : target.getName();
        String key = args.length >= 4 ? args[3] : "admin:" + sender.getName() + ":"
                + playerId + ":" + System.currentTimeMillis();
        long amount = "take".equals(subcommand) ? -value : value;
        String reason = "管理员 " + sender.getName() + " 执行 " + subcommand;
        ExecutorService executor = plugin.getDatabaseExecutor();
        if (executor == null) {
            plugin.send(sender,"general.database-busy");
            return;
        }
        final CommandSender callbackSender = sender;
        final String operation = subcommand;
        final long displayAmount = value;
        final String targetName = playerName;
        final UUID targetId = playerId;
        final String transactionKey = key;
        final long changeAmount = amount;
        final String changeReason = reason;
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    PointChangeResult result;
                    if ("set".equals(operation)) {
                        result = plugin.getApiService().setPoints(targetId,targetName,displayAmount,transactionKey,
                                changeReason,"leveladmin");
                    } else {
                        result = plugin.getApiService().changePoints(targetId,targetName,changeAmount,transactionKey,
                                changeReason,"leveladmin");
                    }
                    final PointChangeResult finalResult = result;
                    plugin.runSync(new Runnable() {
                        @Override
                        public void run() {
                            sendChangeResult(callbackSender,operation,targetName,displayAmount,finalResult);
                        }
                    });
                } catch (Exception exception) {
                    plugin.getLibLogger().error("管理员积分操作失败：" + targetId,exception);
                    plugin.sendLater(callbackSender,"general.database-error");
                }
            }
        });
    }

    private void sendChangeResult(CommandSender sender,String operation,String playerName,long requestedAmount,
                                  PointChangeResult result) {
        if (result.getStatus() == PointChangeStatus.INSUFFICIENT_POINTS) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("player",playerName);
            placeholders.put("points",String.valueOf(result.getAccountBefore().getPoints()));
            plugin.send(sender,"admin.insufficient",placeholders);
            return;
        }
        if (result.getStatus() == PointChangeStatus.DUPLICATE) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("player",playerName);
            placeholders.put("points",String.valueOf(result.getAccountAfter().getPoints()));
            placeholders.put("level",String.valueOf(result.getAccountAfter().getLevel()));
            plugin.send(sender,"admin.duplicate",placeholders);
            return;
        }
        if (result.getAppliedAmount() == 0L) {
            plugin.send(sender,"admin.zero-change");
            return;
        }
        PointAccount after = result.getAccountAfter();
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        placeholders.put("player",playerName);
        placeholders.put("amount",String.valueOf(requestedAmount));
        placeholders.put("points",String.valueOf(after.getPoints()));
        placeholders.put("level",String.valueOf(after.getLevel()));
        if ("add".equals(operation)) {
            plugin.send(sender,"admin.add-success",placeholders);
        } else if ("take".equals(operation)) {
            plugin.send(sender,"admin.take-success",placeholders);
        } else {
            plugin.send(sender,"admin.set-success",placeholders);
        }
    }

    private long parseNumber(CommandSender sender,String raw) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("value",raw);
            plugin.send(sender,"general.invalid-number",placeholders);
            return -1L;
        }
    }

    private void reload(final CommandSender sender) {
        try {
            plugin.reloadRuntimeConfig();
            plugin.send(sender,"admin.reload-success");
            plugin.send(sender,"admin.reload-database-note");
        } catch (Exception e) {
            plugin.getLibLogger().error("重载 MoBoxGame-Level 配置失败",e);
            plugin.send(sender,"admin.reload-failed");
        }
    }

    private void resetReward(CommandSender sender,String[] args) {
        if (args.length < 3) {
            sendUsage(sender);
            return;
        }
        int rewardLevel;
        try {
            rewardLevel = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("value",args[2]);
            plugin.send(sender,"general.invalid-number",placeholders);
            return;
        }
        if (rewardLevel < 1 || !plugin.getRewardService().hasDefinition(rewardLevel)) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("level",String.valueOf(rewardLevel));
            plugin.send(sender,"admin.reward-not-found",placeholders);
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        final UUID playerId = target.getUniqueId();
        final String playerName = target.getName() == null ? args[1] : target.getName();
        final int level = rewardLevel;
        final CommandSender callbackSender = sender;
        ExecutorService executor = plugin.getDatabaseExecutor();
        if (executor == null) {
            plugin.send(sender,"general.database-busy");
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    plugin.getRewardService().resetClaim(playerId,level);
                    plugin.runSync(new Runnable() {
                        @Override
                        public void run() {
                            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                            placeholders.put("player",playerName);
                            placeholders.put("level",String.valueOf(level));
                            plugin.send(callbackSender,"admin.reset-reward-success",placeholders);
                        }
                    });
                } catch (PointsException e) {
                    plugin.getLibLogger().error("重置等级奖励失败：" + playerId + " Lv." + level,e);
                    plugin.sendLater(callbackSender,"general.database-error");
                }
            }
        });
    }

    private void sendUsage(CommandSender sender) {
        for (String line : plugin.getMessages().getList("admin.usage")) {
            sender.sendMessage(line);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        List<String> result = new ArrayList<String>();
        if (!sender.hasPermission(LevelPermissions.ADMIN)) {
            return result;
        }
        if (args.length == 1) {
            addMatches(result,args[0],"add");
            addMatches(result,args[0],"take");
            addMatches(result,args[0],"set");
            addMatches(result,args[0],"reload");
            addMatches(result,args[0],"resetreward");
            return result;
        }
        String subcommand = args[0].toLowerCase();
        if (args.length == 2 && ("add".equals(subcommand) || "take".equals(subcommand)
                || "set".equals(subcommand) || "resetreward".equals(subcommand))) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                addMatches(result,args[1],player.getName());
            }
            return result;
        }
        if (args.length == 3 && "resetreward".equals(subcommand)) {
            for (Integer level : plugin.getRewardService().getRewardLevels()) {
                addMatches(result,args[2],String.valueOf(level));
            }
        }
        return result;
    }

    private void addMatches(List<String> result,String prefix,String candidate) {
        if (candidate != null && candidate.toLowerCase().startsWith(prefix.toLowerCase())) {
            result.add(candidate);
        }
    }
}