package org.moboxmc.MoBoxGame.Level;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.moboxmc.MoBoxGame.Level.API.MoBoxGameLevelApi;
import org.moboxmc.MoBoxGame.Level.API.PointsException;
import org.moboxmc.MoBoxGame.Level.Command.LevelAdminCommand;
import org.moboxmc.MoBoxGame.Level.Command.LevelCommand;
import org.moboxmc.MoBoxGame.Level.Command.PointsCommand;
import org.moboxmc.MoBoxGame.Level.Config.LevelSettings;
import org.moboxmc.MoBoxGame.Level.Database.Database;
import org.moboxmc.MoBoxGame.Level.Database.RewardRepository;
import org.moboxmc.MoBoxGame.Level.Level.LevelCalculator;
import org.moboxmc.MoBoxGame.Level.Listener.PlayerJoinListener;
import org.moboxmc.MoBoxGame.Level.Reward.RewardService;
import org.moboxmc.MoBoxGame.Level.Service.LevelApiService;
import org.moboxmc.MoBoxGame.Level.Service.PointsService;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfigService;
import org.moboxmc.MoBoxGame.Lib.Message.MessageService;
import org.moboxmc.MoBoxGame.Lib.MoBoxGameLib;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Lib.Spigot.SpigotPlatformAdapter;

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
public final class MoBoxGameLevel extends JavaPlugin {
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
    private LevelApiService apiService;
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
            apiService = new LevelApiService(this,pointsService,calculator);

            PointsCommand pointsCommand = new PointsCommand(this);
            LevelCommand levelCommand = new LevelCommand(this);
            LevelAdminCommand adminCommand = new LevelAdminCommand(this);
            registerCommand("points",pointsCommand,pointsCommand);
            registerCommand("level",levelCommand,levelCommand);
            registerCommand("leveladmin",adminCommand,adminCommand);
            getServer().getPluginManager().registerEvents(new PlayerJoinListener(this),this);
            getServer().getServicesManager().register(MoBoxGameLevelApi.class,apiService,this,ServicePriority.Normal);

            platform.getLogger().info("MoBoxGame-Level 已启用，公开 API " + MoBoxGameLevelApi.API_VERSION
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

    public MoBoxGameLevelApi getApiService() {
        return apiService;
    }

    public boolean isShuttingDown() {
        return shuttingDown;
    }

    private void registerCommand(String name,CommandExecutor executor,TabCompleter completer) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            throw new IllegalStateException("plugin.yml 缺少命令：" + name);
        }
        command.setExecutor(executor);
        command.setTabCompleter(completer);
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