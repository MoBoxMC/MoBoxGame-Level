package org.moboxmc.MoBoxGame.Level;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.moboxmc.MoBoxGame.Level.api.LeaderboardEntry;
import org.moboxmc.MoBoxGame.Level.api.MoBoxGameLevelApi;
import org.moboxmc.MoBoxGame.Level.api.PointAccount;
import org.moboxmc.MoBoxGame.Level.api.PointChangeCallback;
import org.moboxmc.MoBoxGame.Level.api.PointChangeResult;
import org.moboxmc.MoBoxGame.Level.api.PointsException;
import org.moboxmc.MoBoxGame.Level.command.LevelAdminCommand;
import org.moboxmc.MoBoxGame.Level.command.LevelCommand;
import org.moboxmc.MoBoxGame.Level.command.PointsCommand;
import org.moboxmc.MoBoxGame.Level.config.LevelSettings;
import org.moboxmc.MoBoxGame.Level.database.Database;
import org.moboxmc.MoBoxGame.Level.database.RewardRepository;
import org.moboxmc.MoBoxGame.Level.level.LevelCalculator;
import org.moboxmc.MoBoxGame.Level.listener.PlayerJoinListener;
import org.moboxmc.MoBoxGame.Level.reward.RewardService;
import org.moboxmc.MoBoxGame.Level.service.PointsService;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfigService;
import org.moboxmc.MoBoxGame.Lib.Message.MessageService;
import org.moboxmc.MoBoxGame.Lib.MoBoxGameLib;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Lib.Spigot.SpigotPlatformAdapter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * MoBoxGame-Level Spigot 插件入口。
 */
public final class MoBoxGameLevel extends JavaPlugin implements MoBoxGameLevelApi {
    private static final String CONFIG_RESOURCE = "moboxgame/level/config.yml";
    private static final String MESSAGES_RESOURCE = "moboxgame/level/messages.yml";

    private final LevelCalculator calculator = new LevelCalculator();
    private volatile LevelSettings settings;
    private volatile boolean shuttingDown;
    private YamlConfigService configService;
    private SpigotPlatformAdapter platform;
    private MoBoxGameLib lib;
    private Database database;
    private PointsService pointsService;
    private RewardRepository rewardRepository;
    private RewardService rewardService;
    private ExecutorService databaseExecutor;

    @Override
    public void onEnable() {
        try {
            configService = new YamlConfigService(getDataFolder().toPath(),CONFIG_RESOURCE,MESSAGES_RESOURCE);
            settings = LevelSettings.load(configService.getConfig());
            platform = new SpigotPlatformAdapter(this,settings.getServerId());
            lib = new MoBoxGameLib(platform,configService);
            lib.start();

            database = new Database(settings.getDatabaseSettings(),platform.getLogger());
            database.initialize();

            databaseExecutor = Executors.newSingleThreadExecutor(new LevelThreadFactory());
            rewardRepository = new RewardRepository(database);
            rewardService = new RewardService(this,rewardRepository,databaseExecutor,configService.getConfig());
            int recovered = rewardRepository.recoverPendingClaims();
            if (recovered > 0) {
                platform.getLogger().warn("已将 " + recovered + " 条未完成等级奖励记录标记为可重试");
            }
            pointsService = new PointsService(database,calculator);

            PointsCommand pointsCommand = new PointsCommand(this);
            LevelCommand levelCommand = new LevelCommand(this);
            LevelAdminCommand adminCommand = new LevelAdminCommand(this);
            getCommand("points").setExecutor(pointsCommand);
            getCommand("points").setTabCompleter(pointsCommand);
            getCommand("level").setExecutor(levelCommand);
            getCommand("level").setTabCompleter(levelCommand);
            getCommand("leveladmin").setExecutor(adminCommand);
            getCommand("leveladmin").setTabCompleter(adminCommand);
            getServer().getPluginManager().registerEvents(new PlayerJoinListener(this),this);
            getServer().getServicesManager().register(MoBoxGameLevelApi.class,this,this,ServicePriority.Normal);

            platform.getLogger().info("MoBoxGame-Level 已启用，公开 API " + API_VERSION
                    + "，MoBoxGame-Lib " + lib.getVersion());
        } catch (Exception e) {
            getLogger().log(Level.SEVERE,"MoBoxGame-Level 初始化失败",e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        shuttingDown = true;
        if (databaseExecutor != null) {
            databaseExecutor.shutdown();
            try {
                if (!databaseExecutor.awaitTermination(5L,TimeUnit.SECONDS)) {
                    databaseExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                databaseExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
            databaseExecutor = null;
        }
        if (platform != null) {
            platform.getScheduler().cancelAll();
        }
        getServer().getServicesManager().unregisterAll(this);
        if (lib != null) {
            lib.stop();
        }
        getLogger().info("MoBoxGame-Level 已停用。");
    }

    public void ensureAccountAsync(final UUID playerId,final String playerName) {
        if (databaseExecutor == null || shuttingDown) {
            return;
        }
        databaseExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    pointsService.ensureAccount(playerId,playerName);
                } catch (PointsException e) {
                    getLibLogger().error("初始化玩家积分账户失败：" + playerId,e);
                }
            }
        });
    }

    public void reloadRuntimeConfig() throws Exception {
        String oldServerId = settings.getServerId();
        lib.reload();
        LevelSettings reloaded = LevelSettings.load(configService.getConfig());
        rewardService.reload(configService.getConfig());
        settings = reloaded;
        if (!oldServerId.equals(reloaded.getServerId())) {
            platform.getLogger().warn("server-id 已修改为 " + reloaded.getServerId() + "，需要重启服务器后生效");
        }
    }

    public LevelSettings getSettings() {
        return settings;
    }

    public LevelCalculator getLevelCalculator() {
        return calculator;
    }

    public PointsService getPointsService() {
        return pointsService;
    }

    public RewardService getRewardService() {
        return rewardService;
    }

    public ExecutorService getDatabaseExecutor() {
        return databaseExecutor;
    }

    public LibLogger getLibLogger() {
        return platform.getLogger();
    }

    public MessageService getMessages() {
        return lib.getMessages();
    }

    public void runSync(Runnable task) {
        if (platform != null && !shuttingDown) {
            platform.getScheduler().runSync(task);
        }
    }

    public void sendLater(final CommandSender sender,final String messageKey,final Object... args) {
        runSync(new Runnable() {
            @Override
            public void run() {
                sender.sendMessage(message(messageKey,args));
            }
        });
    }

    public void sendPlayerLater(final UUID playerId,final String messageKey,final Object... args) {
        runSync(new Runnable() {
            @Override
            public void run() {
                Player player = Bukkit.getPlayer(playerId);
                if (player != null) {
                    player.sendMessage(message(messageKey,args));
                }
            }
        });
    }

    public String message(String key,Object... args) {
        return lib.getMessages().getWithPrefix(key,args);
    }

    public String message(String key,Map<String,?> placeholders) {
        return lib.getMessages().getWithPrefix(key,placeholders);
    }

    public void send(CommandSender sender,String key,Object... args) {
        sender.sendMessage(message(key,args));
    }

    public void send(CommandSender sender,String key,Map<String,?> placeholders) {
        sender.sendMessage(message(key,placeholders));
    }

    @Override
    public String getApiVersion() {
        return API_VERSION;
    }

    @Override
    public org.moboxmc.MoBoxGame.Level.api.LevelProgress getProgress(long points) {
        return calculator.progress(points);
    }

    @Override
    public PointAccount getAccount(UUID playerId) throws PointsException {
        return pointsService.getAccount(playerId);
    }

    @Override
    public PointChangeResult changePoints(UUID playerId,String playerName,long amount,String transactionKey,
                                          String reason,String source) throws PointsException {
        PointChangeResult result = pointsService.changePoints(playerId,playerName,amount,
                transactionKey,reason,source);
        afterPointChange(result);
        return result;
    }

    @Override
    public PointChangeResult setPoints(UUID playerId,String playerName,long targetPoints,String transactionKey,
                                       String reason,String source) throws PointsException {
        PointChangeResult result = pointsService.setPoints(playerId,playerName,targetPoints,
                transactionKey,reason,source);
        afterPointChange(result);
        return result;
    }

    @Override
    public void changePointsAsync(final UUID playerId,final String playerName,final long amount,
                                  final String transactionKey,final String reason,final String source,
                                  final PointChangeCallback callback) {
        if (callback == null) {
            throw new IllegalArgumentException("回调不能为空");
        }
        ExecutorService executor = databaseExecutor;
        if (executor == null || shuttingDown) {
            callback.onFailure(new IllegalStateException("插件尚未完成初始化或正在停用"));
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                PointChangeResult result;
                try {
                    result = changePoints(playerId,playerName,amount,transactionKey,reason,source);
                } catch (Throwable throwable) {
                    callback.onFailure(throwable);
                    return;
                }
                try {
                    callback.onResult(result);
                } catch (Throwable throwable) {
                    getLibLogger().error("积分异步回调执行异常",throwable);
                }
            }
        });
    }

    @Override
    public List<LeaderboardEntry> getLeaderboard(int limit) throws PointsException {
        return pointsService.getLeaderboard(limit);
    }

    @Override
    public List<LeaderboardEntry> getLeaderboard(int limit,int offset) throws PointsException {
        return pointsService.getLeaderboard(limit,offset);
    }

    private void afterPointChange(PointChangeResult result) {
        if (result == null || !result.isApplied()) {
            return;
        }
        final PointAccount before = result.getAccountBefore();
        final PointAccount after = result.getAccountAfter();
        if (before == null || after == null || after.getLevel() <= before.getLevel()) {
            return;
        }
        final UUID playerId = after.getPlayerId();
        final String playerName = after.getPlayerName();
        runSync(new Runnable() {
            @Override
            public void run() {
                Player player = Bukkit.getPlayer(playerId);
                if (player == null) {
                    return;
                }
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("player",playerName);
                placeholders.put("old_level",String.valueOf(before.getLevel()));
                placeholders.put("new_level",String.valueOf(after.getLevel()));
                player.sendMessage(message("level.level-up",placeholders));
            }
        });
        if (settings.isRewardAutoClaim()) {
            final ExecutorService executor = databaseExecutor;
            if (executor != null && !shuttingDown) {
                final int level = after.getLevel();
                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        rewardService.claimEligible(playerId,playerName,level,false);
                    }
                });
            }
        }
    }

    private static final class LevelThreadFactory implements ThreadFactory {
        private final AtomicInteger sequence = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable,"MoBoxGame-Level-DB-" + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}