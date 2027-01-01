package com.mlc.mlcgames.sandgame.gamephase;

import com.mlc.mlcgames.Mlcgames;
import com.mlc.mlcgames.sandgame.Sandgame;
import com.mlc.mlcgames.sandgame.config.SandgameConfig;
import com.mlc.mlcgames.sandgame.items.itemmanager;
import com.mlc.mlcgames.sandgame.items.shopmenuitem;
import com.mlc.mlcgames.sandgame.managers.Bossbarmanager;
import com.mlc.mlcgames.sandgame.menus.SandGameMenu;
import com.mlc.mlcgames.sandgame.menus.ShopMenu;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static com.mlc.mlcgames.Mlcgames.*;

public class sandgameinit {

    public static void init() throws IOException {
        initWithReport();
    }

    public static int initWithReport() throws IOException {
        File file = new File(instance.getDataFolder(), "sandgame.yml");
        if (!file.exists()) {
            instance.saveResource("sandgame.yml", false);
        }
        Mlcgames.sandgameConfiguration = configManager.loadConfig("sandgame.yml");

        // 自动补充插件内默认 sandgame.yml 的新配置项（保留已有配置、价格、文案与点位）
        int mergedKeys = 0;
        try (InputStream in = instance.getResource("sandgame.yml")) {
            if (in != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(in, StandardCharsets.UTF_8));
                mergedKeys = SandgameConfig.mergeDefaults(Mlcgames.sandgameConfiguration, defaults);
            }
        }
        Sandgame.config.load(Mlcgames.sandgameConfiguration);

        // 初始化物品、商店、菜单与 BossBar（必须先于事件与对局使用）
        itemmanager.init();
        shopmenuitem.init();
        SandGameMenu.init();
        ShopMenu.init();
        Bossbarmanager.init();

        // 同步兼容旧字段的消息
        syncLegacyMessages();

        // 安全获取默认世界位置（避免服务器主世界不叫 "world" 时 NPE）
        Location defLoc = Sandgame.defaultWorld().getSpawnLocation();
        boolean[] dirty = {false};
        Sandgame.sand_spawn_loc = loadLocation("spawn_loc", defLoc, dirty);
        Sandgame.team_1_loc = loadLocation("team_1_loc", defLoc, dirty);
        Sandgame.team_2_loc = loadLocation("team_2_loc", defLoc, dirty);
        Sandgame.ready_loc = loadLocation("ready_loc", defLoc, dirty);
        Sandgame.item_spawn_loc_1 = loadLocation("item_spawn_loc_1", defLoc, dirty);
        Sandgame.item_spawn_loc_2 = loadLocation("item_spawn_loc_2", defLoc, dirty);
        Sandgame.team_1_sand_loc = loadLocation("team_1_sand_loc", defLoc, dirty);
        Sandgame.team_2_sand_loc = loadLocation("team_2_sand_loc", defLoc, dirty);
        Sandgame.money_spawn_loc_1 = loadLocation("money_spawn_loc_1", defLoc, dirty);
        Sandgame.money_spawn_loc_2 = loadLocation("money_spawn_loc_2", defLoc, dirty);
        Sandgame.money_spawn_loc_3 = loadLocation("money_spawn_loc_3", defLoc, dirty);
        Sandgame.money_spawn_loc_4 = loadLocation("money_spawn_loc_4", defLoc, dirty);

        if (!Sandgame.isstart) {
            Sandgame.countdown = Sandgame.config.countdown;
            Sandgame.team_1_sand_count = Sandgame.config.initialSand;
            Sandgame.team_2_sand_count = Sandgame.config.initialSand;
            Sandgame.stats.clear();
            Sandgame.phase = Sandgame.hasParticipants() ? Sandgame.Phase.PREPARING : Sandgame.Phase.IDLE;
            // 重启或重载时自动扫除上次残留的带标签及旧版无标签设备与全息文字
            com.mlc.mlcgames.sandgame.managers.DeviceManager.cleanup();
            Sandgame.clearArenaHolograms();
        }
        if (Sandgame.hasParticipants()) {
            Bossbarmanager.updateBossBar();
        }

        // 仅当有新增默认键或缺失位置键时回写，保留现有配置并尽量少改写磁盘文件
        if (mergedKeys > 0 || dirty[0]) {
            Mlcgames.sandgameConfiguration.save(file);
            if (mergedKeys > 0) {
                instance.getLogger().info("[SandGame] 已自动为 sandgame.yml 补充 " + mergedKeys + " 个新配置项（保留现有配置与点位）。");
            }
        }

        // 启动时排查关键点位重合问题（如两边道具生成点重合导致看起来只有一边刷）
        warnIfSameBlock("item_spawn_loc_1", Sandgame.item_spawn_loc_1, "item_spawn_loc_2", Sandgame.item_spawn_loc_2);
        warnIfSameBlock("team_1_sand_loc", Sandgame.team_1_sand_loc, "team_2_sand_loc", Sandgame.team_2_sand_loc);
        return mergedKeys;
    }

    private static void warnIfSameBlock(String k1, Location a, String k2, Location b) {
        if (a == null || b == null || a.getWorld() == null || b.getWorld() == null) return;
        if (a.getWorld().equals(b.getWorld())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ()) {
            instance.getLogger().warning("[SandGame] 配置提醒：" + k1 + " 与 " + k2 + " 位于同一方块，请使用 /sandgame setloc 分别设置！");
        }
    }

    public static void saveLocation(String key, Location loc) throws IOException {
        Mlcgames.sandgameConfiguration.set(key, loc);
        Mlcgames.sandgameConfiguration.save(new File(instance.getDataFolder(), "sandgame.yml"));
    }

    private static Location loadLocation(String key, Location fallback, boolean[] dirty) {
        Location loc = Mlcgames.sandgameConfiguration.getLocation(key);
        if (loc == null || loc.getWorld() == null) {
            loc = fallback.clone();
            Mlcgames.sandgameConfiguration.set(key, loc);
            dirty[0] = true;
        }
        return loc;
    }

    private static void syncLegacyMessages() {
        Sandgame.start_msg = Sandgame.config.prefixed("game_start");
        Sandgame.end_msg_1 = Sandgame.config.prefixed("end_team_1");
        Sandgame.end_msg_2 = Sandgame.config.prefixed("end_team_2");
        Sandgame.end_msg_3 = Sandgame.config.prefixed("end_draw");
        Sandgame.shop_success_msg = Sandgame.config.prefixed("shop_success");
        Sandgame.shop_fail_msg = Sandgame.config.prefixed("shop_fail");
        Sandgame.sand_spawn_msg = Sandgame.config.prefixed("sand_spawn");
        Sandgame.team_join_msg_1 = Sandgame.config.prefixed("team_join_1");
        Sandgame.team_join_msg_2 = Sandgame.config.prefixed("team_join_2");
        Sandgame.team_1_sand_bring_msg = Sandgame.config.prefixed("team_1_sand_bring");
        Sandgame.team_2_sand_bring_msg = Sandgame.config.prefixed("team_2_sand_bring");
        Sandgame.team_1_sand_steal_msg = Sandgame.config.prefixed("team_1_sand_steal");
        Sandgame.team_2_sand_steal_msg = Sandgame.config.prefixed("team_2_sand_steal");
    }
}
