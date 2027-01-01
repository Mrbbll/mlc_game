package com.mlc.mlcgames.sandgame.config;

import com.mlc.mlcgames.sandgame.core.SandgameRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.Map;

import static com.mlc.mlcgames.Mlcgames.miniMessage;

/**
 * 集中管理沙子游戏配置、价格与本地化消息（均支持通过 sandgame.yml 热重载）。
 */
public class SandgameConfig {

    // 节奏与对局
    public int countdown = 30;
    public int initialSand = 10;
    public int startCountdownSeconds = 3;
    public int minPlayersPerTeam = 1;
    public boolean autoBalanceOnStart = true;

    // 经济
    public int incomePerSecond = 3;
    public int emeraldValue = 50;
    public int killReward = 100;
    public int deliverRewardPerSand = 30;
    public int stealReward = 50;

    // 偷沙与沙库
    public int stealTicks = 60;
    public int stealCheckIntervalTicks = 5;
    public double sandBaseRadius = 2.0;
    public double itemSpawnCheckRadius = 2.0;
    public long stealAlertCooldownMs = 4000L;
    public boolean stealInterruptOnDamage = true;
    public double stealCoopMultiplier = 1.5;
    public int lowSandThreshold = 3;

    // 战斗与复活
    public int respawnSeconds = 5;
    public int respawnProtectionSeconds = 2;
    public int reconnectGraceSeconds = 20;
    public boolean dropSandOnDeath = true;
    public boolean keepBaseItemsOnDeath = true;
    public boolean invisBreakOnAttack = true;
    public boolean invisBreakOnDamaged = true;
    public boolean disableFallDamage = true;

    // 商店与设备
    public boolean allowShopCommandInGame = false;
    public int maxDevicesPerTeam = 6;
    public int maxSandGenPerTeam = 1;
    public double deviceNoPlaceRadius = 3.5;
    public double devicePriceStepPercent = 50.0;
    public boolean devicePriceIncludeUpgrades = false;
    public int coinGenInterval = 6;
    public int coinGenFastInterval = 3;
    public int sandGenInterval = 30;
    public double towerRange = 5.0;
    public int towerInterval = 2;
    public double towerDamage = 7.0;
    public double towerUpgradedDamage = 14.0;
    public double bombRadius = 3.5;
    public boolean bombFriendlyFire = false;
    public boolean bombRequireTarget = true;
    public boolean dropperOpensTeamMenu = true;

    public final Map<String, Integer> prices = new HashMap<>();
    public final Map<String, String> messages = new HashMap<>();

    public SandgameConfig() {
        registerDefaultMessages();
        registerDefaultPrices();
    }

    /**
     * 将默认配置中缺失的新键自动补充到现有配置中，保留用户已有设置与点位。
     * @return 本次补充的键数量
     */
    public static int mergeDefaults(FileConfiguration target, FileConfiguration defaults) {
        if (target == null || defaults == null) return 0;
        Map<String, Object> currentMap = new HashMap<>();
        for (String key : target.getKeys(true)) {
            if (!target.isConfigurationSection(key)) {
                currentMap.put(key, target.get(key));
            }
        }
        Map<String, Object> defaultsMap = new HashMap<>();
        for (String key : defaults.getKeys(true)) {
            if (!defaults.isConfigurationSection(key)) {
                defaultsMap.put(key, defaults.get(key));
            }
        }
        int added = SandgameRules.mergeMissingKeys(currentMap, defaultsMap);
        for (Map.Entry<String, Object> entry : currentMap.entrySet()) {
            if (!target.contains(entry.getKey())) {
                target.set(entry.getKey(), entry.getValue());
            }
        }
        return added;
    }

    public void load(FileConfiguration cfg) {
        countdown = Math.max(5, cfg.getInt("settings.countdown", cfg.getInt("countdown", 30)));
        initialSand = Math.max(1, cfg.getInt("settings.initial_sand", 10));
        startCountdownSeconds = Math.max(0, Math.min(15, cfg.getInt("settings.start_countdown_seconds", 3)));
        minPlayersPerTeam = Math.max(0, cfg.getInt("settings.min_players_per_team", 1));
        autoBalanceOnStart = cfg.getBoolean("settings.auto_balance_on_start", true);

        incomePerSecond = Math.max(0, cfg.getInt("settings.income_per_second", 3));
        emeraldValue = Math.max(1, cfg.getInt("settings.emerald_value", 50));
        killReward = Math.max(0, cfg.getInt("settings.kill_reward", 100));
        deliverRewardPerSand = Math.max(0, cfg.getInt("settings.deliver_reward_per_sand", 30));
        stealReward = Math.max(0, cfg.getInt("settings.steal_reward", 50));

        stealTicks = Math.max(10, cfg.getInt("settings.steal_ticks", 60));
        stealCheckIntervalTicks = Math.max(1, Math.min(20, cfg.getInt("settings.steal_check_interval_ticks", 5)));
        sandBaseRadius = Math.max(0.8, cfg.getDouble("settings.sand_base_radius", 2.0));
        itemSpawnCheckRadius = Math.max(0.8, cfg.getDouble("settings.item_spawn_check_radius", 2.0));
        stealAlertCooldownMs = Math.max(500L, cfg.getLong("settings.steal_alert_cooldown_ms", 4000L));
        stealInterruptOnDamage = cfg.getBoolean("settings.steal_interrupt_on_damage", true);
        stealCoopMultiplier = Math.max(1.0, Math.min(3.0, cfg.getDouble("settings.steal_coop_multiplier", 1.5)));
        lowSandThreshold = Math.max(1, cfg.getInt("settings.low_sand_threshold", 3));

        respawnSeconds = Math.max(1, Math.min(30, cfg.getInt("settings.respawn_seconds", 5)));
        respawnProtectionSeconds = Math.max(0, Math.min(10, cfg.getInt("settings.respawn_protection_seconds", 2)));
        reconnectGraceSeconds = Math.max(0, Math.min(120, cfg.getInt("settings.reconnect_grace_seconds", 20)));
        dropSandOnDeath = cfg.getBoolean("settings.drop_sand_on_death", true);
        keepBaseItemsOnDeath = cfg.getBoolean("settings.keep_base_items_on_death", true);
        invisBreakOnAttack = cfg.getBoolean("settings.invis_break_on_attack", true);
        invisBreakOnDamaged = cfg.getBoolean("settings.invis_break_on_damaged", true);
        disableFallDamage = cfg.getBoolean("settings.disable_fall_damage", true);

        allowShopCommandInGame = cfg.getBoolean("settings.allow_shop_command_in_game", false);
        maxDevicesPerTeam = Math.max(1, cfg.getInt("settings.max_devices_per_team", 6));
        maxSandGenPerTeam = Math.max(1, cfg.getInt("settings.max_sand_gen_per_team", 1));
        deviceNoPlaceRadius = Math.max(0.0, Math.min(12.0, cfg.getDouble("settings.device_no_place_radius", 3.5)));
        devicePriceStepPercent = Math.max(0.0, Math.min(500.0, cfg.getDouble("settings.device_price_step_percent", 50.0)));
        devicePriceIncludeUpgrades = cfg.getBoolean("settings.device_price_include_upgrades", false);
        coinGenInterval = Math.max(1, cfg.getInt("settings.coin_gen_interval", 6));
        coinGenFastInterval = Math.max(1, cfg.getInt("settings.coin_gen_fast_interval", 3));
        sandGenInterval = Math.max(1, cfg.getInt("settings.sand_gen_interval", 30));
        towerRange = Math.max(1.5, cfg.getDouble("settings.tower_range", 5.0));
        towerInterval = Math.max(1, cfg.getInt("settings.tower_interval", 2));
        towerDamage = Math.max(0.5, cfg.getDouble("settings.tower_damage", 7.0));
        towerUpgradedDamage = Math.max(towerDamage, cfg.getDouble("settings.tower_upgraded_damage", 14.0));
        bombRadius = Math.max(1.0, cfg.getDouble("settings.bomb_radius", 3.5));
        bombFriendlyFire = cfg.getBoolean("settings.bomb_friendly_fire", false);
        bombRequireTarget = cfg.getBoolean("settings.bomb_require_target", true);
        dropperOpensTeamMenu = cfg.getBoolean("settings.dropper_opens_team_menu", true);

        for (String key : new HashMap<>(prices).keySet()) {
            prices.put(key, Math.max(0, cfg.getInt("prices." + key, prices.get(key))));
        }
        for (String key : new HashMap<>(messages).keySet()) {
            messages.put(key, cfg.getString("messages." + key, messages.get(key)));
        }
    }

    public void saveTo(FileConfiguration cfg) {
        cfg.set("settings.countdown", countdown);
        cfg.set("settings.initial_sand", initialSand);
        cfg.set("settings.start_countdown_seconds", startCountdownSeconds);
        cfg.set("settings.min_players_per_team", minPlayersPerTeam);
        cfg.set("settings.auto_balance_on_start", autoBalanceOnStart);
        cfg.set("settings.income_per_second", incomePerSecond);
        cfg.set("settings.emerald_value", emeraldValue);
        cfg.set("settings.kill_reward", killReward);
        cfg.set("settings.deliver_reward_per_sand", deliverRewardPerSand);
        cfg.set("settings.steal_reward", stealReward);
        cfg.set("settings.steal_ticks", stealTicks);
        cfg.set("settings.steal_check_interval_ticks", stealCheckIntervalTicks);
        cfg.set("settings.sand_base_radius", sandBaseRadius);
        cfg.set("settings.item_spawn_check_radius", itemSpawnCheckRadius);
        cfg.set("settings.steal_alert_cooldown_ms", stealAlertCooldownMs);
        cfg.set("settings.steal_interrupt_on_damage", stealInterruptOnDamage);
        cfg.set("settings.steal_coop_multiplier", stealCoopMultiplier);
        cfg.set("settings.low_sand_threshold", lowSandThreshold);
        cfg.set("settings.respawn_seconds", respawnSeconds);
        cfg.set("settings.respawn_protection_seconds", respawnProtectionSeconds);
        cfg.set("settings.reconnect_grace_seconds", reconnectGraceSeconds);
        cfg.set("settings.drop_sand_on_death", dropSandOnDeath);
        cfg.set("settings.keep_base_items_on_death", keepBaseItemsOnDeath);
        cfg.set("settings.invis_break_on_attack", invisBreakOnAttack);
        cfg.set("settings.invis_break_on_damaged", invisBreakOnDamaged);
        cfg.set("settings.disable_fall_damage", disableFallDamage);
        cfg.set("settings.allow_shop_command_in_game", allowShopCommandInGame);
        cfg.set("settings.max_devices_per_team", maxDevicesPerTeam);
        cfg.set("settings.max_sand_gen_per_team", maxSandGenPerTeam);
        cfg.set("settings.device_no_place_radius", deviceNoPlaceRadius);
        cfg.set("settings.device_price_step_percent", devicePriceStepPercent);
        cfg.set("settings.device_price_include_upgrades", devicePriceIncludeUpgrades);
        cfg.set("settings.coin_gen_interval", coinGenInterval);
        cfg.set("settings.coin_gen_fast_interval", coinGenFastInterval);
        cfg.set("settings.sand_gen_interval", sandGenInterval);
        cfg.set("settings.tower_range", towerRange);
        cfg.set("settings.tower_interval", towerInterval);
        cfg.set("settings.tower_damage", towerDamage);
        cfg.set("settings.tower_upgraded_damage", towerUpgradedDamage);
        cfg.set("settings.bomb_radius", bombRadius);
        cfg.set("settings.bomb_friendly_fire", bombFriendlyFire);
        cfg.set("settings.bomb_require_target", bombRequireTarget);
        cfg.set("settings.dropper_opens_team_menu", dropperOpensTeamMenu);
        for (Map.Entry<String, Integer> entry : prices.entrySet()) {
            cfg.set("prices." + entry.getKey(), entry.getValue());
        }
    }

    public int priceOf(String itemId, int fallback) {
        return prices.getOrDefault(itemId, fallback);
    }

    public Component message(String key, TagResolver... resolvers) {
        String raw = messages.getOrDefault(key, key);
        return miniMessage.deserialize(raw, resolvers);
    }

    public Component prefixed(String key, TagResolver... resolvers) {
        String prefix = messages.getOrDefault("prefix", "");
        String raw = messages.getOrDefault(key, key);
        return miniMessage.deserialize(prefix + raw, resolvers);
    }

    public Component raw(String miniMessageText, TagResolver... resolvers) {
        return miniMessage.deserialize(miniMessageText, resolvers);
    }

    public static TagResolver unparsed(String key, String value) {
        return Placeholder.unparsed(key, value == null ? "" : value);
    }

    public static TagResolver unparsed(String key, Object value) {
        return Placeholder.unparsed(key, value == null ? "" : String.valueOf(value));
    }

    private void registerDefaultPrices() {
        prices.put("sand", 1200);
        prices.put("stonesword", 300);
        prices.put("ironsword", 600);
        prices.put("diamondsword", 1100);
        prices.put("knockbackstick", 450);
        prices.put("beef", 50);
        prices.put("cobweb", 150);
        prices.put("bow", 300);
        prices.put("flamebow", 850);
        prices.put("crossbow", 550);
        prices.put("arrow", 10);
        prices.put("goldenapple", 150);
        prices.put("iron_chestplate", 200);
        prices.put("iron_leggings", 180);
        prices.put("iron_boots", 150);
        prices.put("invispotion", 300);
        prices.put("speedpotion", 300);
        prices.put("jumppotion", 300);
        prices.put("regenpotion", 300);
        prices.put("endpeal", 1000);
        prices.put("coingen", 400);
        prices.put("coingenfast", 400);
        prices.put("bomb", 300);
        prices.put("tower", 300);
        prices.put("towerdmg", 300);
        prices.put("towerarmor", 100);
        prices.put("sandgen", 2500);
    }

    private void registerDefaultMessages() {
        messages.put("prefix", "<dark_gray>[<#e6c35c>沙子游戏<dark_gray>] <reset>");
        messages.put("game_start", "<green><b>对局开始！</b> <gray>保卫己方沙库，抢夺中央沙子或潜入敌营偷沙！");
        messages.put("game_start_countdown", "<yellow>对局将在 <b><seconds></b> 秒后开始…");
        messages.put("game_rules", "<gold>玩法速览：<gray>右键木桶打开商店 | 踩入敌方沙库偷沙 | 带沙回己方沙库加分 | 沙子归零判负");
        messages.put("end_team_1", "<red><b>红队胜利！</b> <gray>蓝队沙库已耗尽。");
        messages.put("end_team_2", "<blue><b>蓝队胜利！</b> <gray>红队沙库已耗尽。");
        messages.put("end_draw", "<yellow><b>平局！</b> <gray>双方沙库同时耗尽。");
        messages.put("end_force", "<gray><b>对局已结束</b> <dark_gray>（管理员终止）");
        messages.put("end_mvp", "<gold><b>MVP：</b><yellow><player> <gray>（击杀 <kills> | 交沙 <delivered> | 偷沙 <stolen>）");
        messages.put("end_summary", "<gray>本场时长：<white><duration> <dark_gray>| <red>红队沙：<red><team1_sand> <dark_gray>| <blue>蓝队沙：<blue><team2_sand>");
        messages.put("shop_success", "<green>购买成功！<white><item> <dark_gray>(-<price> 金币，剩余 <yellow><balance><dark_gray>)");
        messages.put("shop_fail", "<red>金币不足！<gray>需要 <yellow><price><gray> 金币，还差 <red><missing><gray> 金币。");
        messages.put("sand_spawn", "<gold><b>中央沙堆已刷新！</b> <gray>快去抢夺沙子与补给！");
        messages.put("item_spawn", "<aqua><b>道具补给已刷新！</b> <gray><point> 出现了 <white><b><item></b><gray>，快去拾取！");
        messages.put("wave_countdown", "<yellow>下一波补给将在 <b><seconds></b> 秒后刷新…");
        messages.put("low_sand_alert", "<red><b>警报！</b> <team><red>的沙子仅剩 <b><count></b> 个！");
        messages.put("team_join_1", "<green>你已加入 <red><b>红队</b> <gray>（当前 <count> 人）");
        messages.put("team_join_2", "<green>你已加入 <blue><b>蓝队</b> <gray>（当前 <count> 人）");
        messages.put("team_leave", "<yellow>你已离开沙子游戏。");
        messages.put("team_join_prepare", "<green>你已进入沙子游戏准备区，右键<white>投掷器<green>或使用 <yellow>/sandgame team <green>选择队伍！");
        messages.put("team_1_sand_bring", "<red><b><player></b> <gray>为红队带回 <yellow><b><amount></b> <gray>个沙子！（当前共 <red><b><count></b><gray>）");
        messages.put("team_2_sand_bring", "<blue><b><player></b> <gray>为蓝队带回 <yellow><b><amount></b> <gray>个沙子！（当前共 <blue><b><count></b><gray>）");
        messages.put("team_1_sand_steal", "<blue><b><player></b> <gray>偷走了 <red>红队 <gray>的 1 个沙子！（红队剩余 <red><b><count></b><gray>）");
        messages.put("team_2_sand_steal", "<red><b><player></b> <gray>偷走了 <blue>蓝队 <gray>的 1 个沙子！（蓝队剩余 <blue><b><count></b><gray>）");
        messages.put("steal_alert_team_1", "<red><b>[警报]</b> <yellow>敌方正在偷取红队沙子！快回防！");
        messages.put("steal_alert_team_2", "<red><b>[警报]</b> <yellow>敌方正在偷取蓝队沙子！快回防！");
        messages.put("steal_interrupted", "<red><b>你的偷沙进度已被敌方攻击打断！</b>");
        messages.put("player_disconnected", "<yellow><b><player></b> <gray>已断线，可在 <white><seconds> <gray>秒内重连返回对局。");
        messages.put("player_reconnected", "<green><b><player></b> <gray>已重连并回到对局！");
        messages.put("player_forfeit_disconnect", "<red><b><player></b> <gray>重连超时，已自动离队。");
        messages.put("device_forbidden_zone", "<red>出生点/沙库/资源刷新点周围 <yellow><radius> <red>格内禁止放置设备！");
        messages.put("sand_gen_limit", "<red>每队最多只能放置 <yellow><count> <red>台沙子生成器！");
        messages.put("end_rank_header", "<gold><b>=== 本场综合贡献榜 ===");
        messages.put("end_rank_line", "<gray>#<rank> <white><player> <dark_gray>| <gray>击杀 <white><kills> <gray>交沙 <yellow><delivered> <gray>偷沙 <gold><stolen> <gray>死亡 <dark_gray><deaths>");
        messages.put("kill_broadcast", "<killer> <gray>击败了 <victim><gray>！（+<reward> 金币）");
        messages.put("kill_by_tower", "<victim> <gray>被 <team><gray>的防御塔击倒了！");
        messages.put("kill_by_void", "<victim> <gray>跌入了虚空！");
        messages.put("respawn_title", "<red><b>你已阵亡</b>");
        messages.put("respawn_subtitle", "<yellow><seconds> 秒后复活");
        messages.put("respawn_done", "<green>已复活！获得 <seconds> 秒保护。");
        messages.put("device_placed", "<green>已放置 <white><item><green>！");
        messages.put("device_limit", "<red>本队设备已达上限（<count> 个）！");
        messages.put("device_no_space", "<red>这里空间不足或已有其他设备，无法放置。");
        messages.put("device_not_found", "<red>附近没有可升级的设备。");
        messages.put("device_not_owner", "<red>只能升级己方队伍的设备！");
        messages.put("device_wrong_type_speed", "<red>速度插件只能用于金币生成器！");
        messages.put("device_wrong_type_attack", "<red>攻击插件只能用于防御塔！");
        messages.put("device_already_upgraded", "<red>该设备已安装此升级插件。");
        messages.put("device_upgraded_speed", "<green>金币生成器已加速！（每 <seconds> 秒产出 1 绿宝石）");
        messages.put("device_upgraded_attack", "<green>防御塔攻击已强化！（伤害 <amount>）");
        messages.put("device_upgraded_armor", "<green>设备已获得护甲！（可抵挡 1 次炸弹）");
        messages.put("bomb_no_target", "<red>3.5 格内没有可拆除的敌方设备，炸弹未消耗。");
        messages.put("bomb_armor_blocked", "<yellow>护甲抵挡了炸弹爆炸！");
        messages.put("bomb_destroyed", "<green>炸弹成功摧毁了 <yellow><count> <green>个设备！");
    }
}
