package org.moboxmc.MoBoxGame.Level.Command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Level.Config.LevelPermissions;
import org.moboxmc.MoBoxGame.Level.MoBoxGameLevel;
import org.moboxmc.MoBoxGame.Level.API.LeaderboardEntry;
import org.moboxmc.MoBoxGame.Level.API.PointAccount;
import org.moboxmc.MoBoxGame.Level.API.PointsException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * /points 命令。
 */
public final class PointsCommand implements CommandExecutor, TabCompleter {
    private final MoBoxGameLevel plugin;

    public PointsCommand(MoBoxGameLevel plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player)) {
                plugin.send(sender,"general.player-only");
                return true;
            }
            Player player = (Player) sender;
            showAccount(sender,player.getUniqueId(),player.getName());
            return true;
        }
        if ("top".equalsIgnoreCase(args[0])) {
            int page = parsePage(sender,args.length >= 2 ? args[1] : "1");
            if (page > 0) {
                showLeaderboard(sender,page);
            }
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("player",args[0]);
            plugin.send(sender,"general.player-not-found",placeholders);
            return true;
        }
        if (sender instanceof Player && !((Player) sender).getUniqueId().equals(target.getUniqueId())
                && !sender.hasPermission(LevelPermissions.POINTS_OTHER)) {
            plugin.send(sender,"general.no-permission");
            return true;
        }
        showAccount(sender,target.getUniqueId(),target.getName());
        return true;
    }

    private int parsePage(CommandSender sender,String raw) {
        try {
            int page = Integer.parseInt(raw);
            if (page < 1 || page > 100000) {
                throw new NumberFormatException("page out of range");
            }
            return page;
        } catch (NumberFormatException e) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("value",raw);
            plugin.send(sender,"general.invalid-number",placeholders);
            return -1;
        }
    }

    private void showAccount(final CommandSender sender,final java.util.UUID playerId,final String playerName) {
        ExecutorService executor = plugin.getDatabaseExecutor();
        if (executor == null) {
            plugin.send(sender,"general.database-busy");
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final PointAccount account = plugin.getPointsService().getAccount(playerId);
                    plugin.runSync(new Runnable() {
                        @Override
                        public void run() {
                            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                            placeholders.put("player",playerName);
                            placeholders.put("points",String.valueOf(account.getPoints()));
                            placeholders.put("level",String.valueOf(account.getLevel()));
                            plugin.send(sender,"points.info",placeholders);
                        }
                    });
                } catch (PointsException e) {
                    plugin.getLibLogger().error("读取积分失败：" + playerId,e);
                    plugin.sendLater(sender,"general.database-error");
                }
            }
        });
    }

    private void showLeaderboard(final CommandSender sender,final int page) {
        ExecutorService executor = plugin.getDatabaseExecutor();
        if (executor == null) {
            plugin.send(sender,"general.database-busy");
            return;
        }
        final int pageSize = plugin.getSettings().getLeaderboardPageSize();
        final int offset = (page - 1) * pageSize;
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<LeaderboardEntry> entries = plugin.getPointsService()
                            .getLeaderboard(pageSize,offset);
                    plugin.runSync(new Runnable() {
                        @Override
                        public void run() {
                            Map<String,Object> header = new LinkedHashMap<String,Object>();
                            header.put("page",String.valueOf(page));
                            plugin.send(sender,"points.top-header",header);
                            if (entries.isEmpty()) {
                                plugin.send(sender,"points.top-empty");
                                return;
                            }
                            for (LeaderboardEntry entry : entries) {
                                Map<String,Object> line = new LinkedHashMap<String,Object>();
                                line.put("rank",String.valueOf(entry.getRank()));
                                line.put("player",entry.getPlayerName());
                                line.put("points",String.valueOf(entry.getPoints()));
                                line.put("level",String.valueOf(entry.getLevel()));
                                plugin.send(sender,"points.top-line",line);
                            }
                            if (entries.size() == pageSize) {
                                Map<String,Object> footer = new LinkedHashMap<String,Object>();
                                footer.put("next_page",String.valueOf(page + 1));
                                plugin.send(sender,"points.top-footer",footer);
                            }
                        }
                    });
                } catch (PointsException e) {
                    plugin.getLibLogger().error("读取积分排行榜失败",e);
                    plugin.sendLater(sender,"general.database-error");
                }
            }
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        List<String> result = new ArrayList<String>();
        if (args.length == 1) {
            addMatches(result,args[0],"top");
            for (Player player : Bukkit.getOnlinePlayers()) {
                addMatches(result,args[0],player.getName());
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