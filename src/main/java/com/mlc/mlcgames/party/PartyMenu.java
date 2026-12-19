package com.mlc.mlcgames.party;

import com.mlc.mlcgames.party.core.PartyConfig;
import com.mlc.mlcgames.party.core.PartySession;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

import static com.mlc.mlcgames.party.PartyMenuStyle.*;

final class PartyMenu implements InventoryHolder {
    record Game(String id, String category, String name, String instructions, int min, int max,
                Map<String, UUID> worlds, String unavailable) {
        List<String> maps() {
            return worlds.entrySet().stream().filter(entry -> Bukkit.getWorld(entry.getValue()) != null)
                    .map(Map.Entry::getKey).toList();
        }

        String problem() {
            if (unavailable != null) return unavailable;
            return maps().isEmpty() ? "地图世界未加载" : null;
        }

        static Game from(PartyConfig config, String category, Map<String, UUID> worlds) {
            var plain = PlainTextComponentSerializer.plainText();
            String problem = !config.rules.getBoolean("enabled") ? "暂未启用"
                    : config.configuredMaps().isEmpty() ? "地图尚未配置"
                    : worlds.isEmpty() ? "地图校验失败或未保存" : null;
            return new Game(config.id, category, plain.serialize(config.message("name")),
                    plain.serialize(config.message("instructions")), config.rules.getInt("players.min"),
                    config.rules.getInt("players.max"), worlds, problem);
        }

        static Game invalid(String id, String category) {
            return new Game(id, category, id, "", 0, 0, Map.of(), "配置读取失败");
        }
    }

    private final PartyModule module;
    private final Player viewer;
    private final Map<String, Game> catalog;
    private final PartySession session;
    private final Inventory inventory;
    private final Map<Integer, Runnable> actions = new HashMap<>();

    private PartyMenu(PartyModule module, Player viewer, Map<String, Game> catalog, String title, PartyPage<?> page) {
        this.module = module;
        this.viewer = viewer;
        this.catalog = catalog;
        this.session = module.currentSession();
        inventory = Bukkit.createInventory(this, 54, text(title + " · " + (page.index() + 1) + "/" + page.pages(), TITLE));
        frame(inventory);
    }

    static void open(PartyModule module, Player viewer, Map<String, Game> catalog) {
        games(module, viewer, catalog, 0);
    }

    private static void games(PartyModule module, Player viewer, Map<String, Game> catalog, int requested) {
        var page = PartyPage.of(catalog.values().stream()
                .sorted(Comparator.comparing((Game game) -> game.problem() != null).thenComparing(Game::category))
                .toList(), requested);
        PartyMenu menu = new PartyMenu(module, viewer, catalog, "小游戏派对", page);
        menu.navigation(page, next -> games(module, viewer, catalog, next));
        menu.status();
        for (int i = 0; i < page.items().size(); i++) {
            menu.gameButton(PartyPage.slot(i), page.items().get(i), page.index());
        }
        if (page.items().isEmpty()) menu.button(22, Material.BARRIER, "暂无小游戏", ERROR, null);
        viewer.openInventory(menu.inventory);
    }

    private void gameButton(int slot, Game game, int page) {
        boolean current = session != null && session.config.id.equals(game.id());
        List<Component> lore = new ArrayList<>();
        String range = game.min() == 1 ? "可单人 · 1–" : game.min() + "–";
        lore.add(text(categoryName(game.category()), MUTED).append(
                text(game.max() > 0 ? "   " + range + game.max() + " 人" : "", GOLD)));
        game.instructions().lines().forEach(line -> {
            for (int start = 0; start < line.length();) {
                int end = line.offsetByCodePoints(start, Math.min(19, line.codePointCount(start, line.length())));
                lore.add(text(line.substring(start, end), BODY));
                start = end;
            }
        });
        lore.add(Component.empty());
        if (current) {
            lore.add(text("当前派对 · " + stateName(session.state()), GOLD));
            joinAction(slot, game.id(), lore);
        } else if (game.problem() != null) {
            lore.add(text(game.problem(), ERROR));
        } else if (session != null) {
            lore.add(text("请等待当前派对结束", MUTED));
        } else if (game.maps().size() == 1) {
            String map = game.maps().getFirst();
            lore.add(text("左键加入 · " + map, MINT));
            actions.put(slot, () -> execute("join", game.id(), map));
        } else {
            lore.add(text("左键选择地图 · 共 " + game.maps().size() + " 张", MINT));
            actions.put(slot, () -> maps(game.id(), page, 0));
        }
        inventory.setItem(slot, item(icon(game.id()), game.name(), current ? GOLD : MINT, lore));
    }

    private void maps(String id, int back, int requested) {
        Game game = catalog.get(id);
        if (game.problem() != null || module.currentSession() != null) {
            games(module, viewer, catalog, back);
            return;
        }
        var page = PartyPage.of(game.maps(), requested);
        PartyMenu menu = new PartyMenu(module, viewer, catalog, "选择地图", page);
        menu.navigation(page, next -> maps(id, back, next));
        menu.button(4, icon(id), game.name(), GOLD, null, text("选择一张地图加入派对", BODY));
        menu.button(45, Material.ARROW, "返回游戏列表", MINT, () -> games(module, viewer, catalog, back));
        for (int i = 0; i < page.items().size(); i++) {
            String map = page.items().get(i);
            menu.button(PartyPage.slot(i), Material.MAP, map, MINT,
                    () -> menu.execute("join", id, map), text("左键加入", GOLD));
        }
        viewer.openInventory(menu.inventory);
    }

    private void navigation(PartyPage<?> page, IntConsumer show) {
        if (page.index() > 0) button(46, Material.SPECTRAL_ARROW, "上一页", MINT, () -> show.accept(page.index() - 1));
        if (page.index() + 1 < page.pages()) button(52, Material.SPECTRAL_ARROW, "下一页", MINT, () -> show.accept(page.index() + 1));
        button(51, Material.CLOCK, "刷新状态", MINT, () -> show.accept(page.index()));
    }

    private void status() {
        if (session == null) {
            long available = catalog.values().stream().filter(game -> game.problem() == null).count();
            button(4, Material.FIREWORK_ROCKET, "小游戏派对", GOLD, null,
                    text("共 " + catalog.size() + " 款 · 已开放 " + available + " 款", BODY),
                    text(available == 0 ? "等待管理员配置并开放地图" : "选择游戏加入，等待管理员开局", MUTED));
            if (module.recovery().pending(viewer)) {
                button(49, Material.ENDER_CHEST, "恢复玩家状态", GOLD, () -> execute("leave"));
            }
            return;
        }
        Game game = catalog.get(session.config.id);
        int count = session.players().size();
        int min = session.config.rules.getInt("players.min");
        List<Component> lore = new ArrayList<>();
        lore.add(text(stateName(session.state()) + " · " + count + "/" + session.config.rules.getInt("players.max") + " 人", BODY));
        joinAction(4, game.id(), lore);
        inventory.setItem(4, item(icon(game.id()), game.name(), GOLD, lore));
        if (session.member(viewer)) {
            button(45, Material.OAK_DOOR, "退出派对", ERROR, () -> execute("leave"), text("左键离开当前游戏", MUTED));
        }
        if (viewer.hasPermission("mlcgames.party.admin") && session.state() == PartySession.State.WAITING) {
            if (count >= min) button(49, Material.EMERALD, "开始游戏", GOLD, () -> execute("start"));
            else button(49, Material.CLOCK, "还差 " + (min - count) + " 人", MUTED, null);
        }
    }

    private void joinAction(int slot, String id, List<Component> lore) {
        if (session.member(viewer)) lore.add(text("你已加入", MINT));
        else if (session.state() != PartySession.State.WAITING) lore.add(text("已停止加入", MUTED));
        else if (session.players().size() >= session.config.rules.getInt("players.max")) lore.add(text("人数已满", ERROR));
        else {
            lore.add(text("左键加入当前队伍", MINT));
            actions.put(slot, () -> execute("join", id));
        }
    }

    private void execute(String... args) {
        if (module.currentSession() != session) {
            open(module, viewer, catalog);
            return;
        }
        viewer.closeInventory();
        module.execute(viewer, args);
    }

    void click(InventoryClickEvent event) {
        event.setCancelled(true);
        if (event.getWhoClicked() != viewer || event.getClick() != ClickType.LEFT
                || event.getRawSlot() < 0 || event.getRawSlot() >= inventory.getSize()) return;
        Runnable action = actions.get(event.getRawSlot());
        if (action == null) return;
        Bukkit.getScheduler().runTask(module.plugin(), () -> {
            if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory().getHolder() == this
                    && viewer.hasPermission("mlcgames.party.play")) action.run();
        });
    }

    @Override public Inventory getInventory() { return inventory; }

    private void button(int slot, Material icon, String name, int color, Runnable action, Component... lore) {
        inventory.setItem(slot, item(icon, name, color, List.of(lore)));
        if (action != null) actions.put(slot, action);
    }

    private static String stateName(PartySession.State state) {
        return switch (state) {
            case WAITING -> "等待加入";
            case PREPARING, READY -> "准备中";
            case COUNTDOWN -> "倒计时";
            case RUNNING -> "进行中";
            case RESETTING -> "重置场地";
            case ENDING -> "结算中";
        };
    }

    private static String categoryName(String category) {
        return switch (category) {
            case "arcade" -> "休闲";
            case "building" -> "建造";
            case "combat" -> "对战";
            case "cooperation" -> "合作";
            case "deduction" -> "推理";
            case "exploration" -> "探索";
            case "racing" -> "竞速";
            case "reaction" -> "反应";
            case "sports" -> "运动";
            case "survival" -> "生存";
            default -> category;
        };
    }

    private static Material icon(String id) {
        return switch (id) {
            case "believer" -> Material.SLIME_BLOCK;
            case "repel" -> Material.STICK;
            case "hotpotever" -> Material.BAKED_POTATO;
            case "tntrun" -> Material.TNT;
            case "spleef" -> Material.DIAMOND_SHOVEL;
            case "bowspleef" -> Material.BOW;
            case "snowmix" -> Material.SNOW_BLOCK;
            case "woolwars" -> Material.RED_WOOL;
            case "finder" -> Material.EGG;
            case "elytra" -> Material.ELYTRA;
            case "mutouren" -> Material.ARMOR_STAND;
            case "parkourrace" -> Material.GOLDEN_BOOTS;
            case "chair" -> Material.MINECART;
            case "poolwar" -> Material.WATER_BUCKET;
            case "dropper" -> Material.FEATHER;
            case "golf" -> Material.ENDER_PEARL;
            case "fishing" -> Material.FISHING_ROD;
            case "miner" -> Material.IRON_PICKAXE;
            case "car_race" -> Material.CARROT_ON_A_STICK;
            case "build_guess" -> Material.WRITABLE_BOOK;
            case "build_parkour" -> Material.BRICKS;
            case "battle" -> Material.DIAMOND_SWORD;
            case "bedwars" -> Material.RED_BED;
            case "blaze_capture" -> Material.BLAZE_ROD;
            case "blaze_police" -> Material.IRON_BARS;
            case "blaze_team" -> Material.BLAZE_POWDER;
            case "cloud" -> Material.WHITE_CARPET;
            case "duel" -> Material.IRON_SWORD;
            case "hunger" -> Material.COOKED_BEEF;
            case "job_pvp" -> Material.DIAMOND_CHESTPLATE;
            case "one_arrow" -> Material.ARROW;
            case "pillar" -> Material.QUARTZ_PILLAR;
            case "sheepwars" -> Material.WHITE_WOOL;
            case "surgame" -> Material.STONE_AXE;
            case "tntwars" -> Material.TNT_MINECART;
            case "bomb" -> Material.REDSTONE_TORCH;
            case "foodparty" -> Material.CAKE;
            case "endless_wolf" -> Material.BONE;
            case "hideseek" -> Material.CARVED_PUMPKIN;
            case "killerever" -> Material.IRON_AXE;
            case "mining" -> Material.DIAMOND_PICKAXE;
            case "blockrace" -> Material.GRASS_BLOCK;
            case "random_parkour" -> Material.RABBIT_FOOT;
            case "color" -> Material.CYAN_CONCRETE;
            case "tsays" -> Material.NOTE_BLOCK;
            case "dodgeball" -> Material.SNOWBALL;
            case "football" -> Material.BLACK_WOOL;
            case "disastersnow" -> Material.POWDER_SNOW_BUCKET;
            case "firstoutwins" -> Material.OAK_PLANKS;
            case "live" -> Material.COMPASS;
            case "pacman" -> Material.GOLDEN_APPLE;
            case "sneak" -> Material.VINE;
            default -> Material.NETHER_STAR;
        };
    }
}
