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
import org.moboxmc.MoBoxGame.Lib.API.LibApi;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfigService;
import org.moboxmc.MoBoxGame.Lib.Message.MessageService;
import org.moboxmc.MoBoxGame.Lib.Message.YamlMessageService;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
    private LibApi lib;
    private volatile MessageService messages;
    private Database database;
    private PointsService pointsService;
    private RewardRepository rewardRepository;
    private RewardService rewardService;
    private LevelApiService apiService;
    private ExecutorService databaseExecutor;

    @Override
    public void onEnable() {
        try {
            lib = Bukkit.getServicesManager().load(LibApi.class);
            if (lib == null) {
                getLogger().severe("MoBoxGame-Lib 未加载，MoBoxGame-Level 无法启动");
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
            prepareLocalTemplates();
            configService = new YamlConfigService(getDataFolder().toPath(),CONFIG_RESOURCE,MESSAGES_RESOURCE);
            settings = LevelSettings.load(configService.getConfig());
            messages = new YamlMessageService(configService.getMessages());

            database = new Database(settings.getDatabaseSettings(),getLibLogger());
            database.initialize();

            databaseExecutor = Executors.newSingleThreadExecutor(new LevelThreadFactory());
            rewardRepository = new RewardRepository(database);
            rewardService = new RewardService(this,rewardRepository,databaseExecutor,configService.getConfig());
            int recovered = rewardRepository.recoverPendingClaims();
            if (recovered > 0) {
                getLibLogger().warn("已将 " + recovered + " 条未完成等级奖励记录标记为可重试");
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

            getLibLogger().info("MoBoxGame-Level 已启用，公开 API " + MoBoxGameLevelApi.API_VERSION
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
        getServer().getServicesManager().unregisterAll(this);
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
        prepareLocalTemplates();
        configService.reload();
        LevelSettings reloaded = LevelSettings.load(configService.getConfig());
        messages = new YamlMessageService(configService.getMessages());
        rewardService.reload(configService.getConfig());
        settings = reloaded;
        getLibLogger().info("MoBoxGame-Level 配置与消息已重新加载");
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
        return lib.getPlatform().getLogger();
    }

    public MessageService getMessages() {
        return messages;
    }

    public void runSync(Runnable task) {
        if (!shuttingDown) {
            Bukkit.getScheduler().runTask(this,task);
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
        return messages.getWithPrefix(key,args);
    }

    public String message(String key,Map<String,?> placeholders) {
        return messages.getWithPrefix(key,placeholders);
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

    private void prepareLocalTemplates() throws IOException {
        Path dataDirectory = getDataFolder().toPath().toAbsolutePath().normalize();
        Files.createDirectories(dataDirectory);
        Path configPath = dataDirectory.resolve("config.yml");
        if (!Files.exists(configPath)) {
            copyResource(CONFIG_RESOURCE,configPath);
        }
        Config localConfig = new YamlConfig(configPath);
        String messagesFile = localConfig.getString("messages.file","messages.yml");
        Path messagesPath = dataDirectory.resolve(messagesFile).normalize();
        if (!messagesPath.startsWith(dataDirectory)) {
            throw new IOException("消息文件必须位于插件数据目录内：" + messagesFile);
        }
        if (!Files.exists(messagesPath)) {
            copyResource(MESSAGES_RESOURCE,messagesPath);
        }
    }

    private void copyResource(String resource,Path target) throws IOException {
        InputStream input = getResource(resource);
        if (input == null) {
            throw new IOException("找不到插件资源：" + resource);
        }
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try {
            Files.copy(input,target,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            input.close();
        }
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