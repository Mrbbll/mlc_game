package com.mlc.mlcgames.party.combat.jobpvp;

import com.mlc.mlcgames.party.PartyPage;
import com.mlc.mlcgames.party.core.PartyConfig;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.mlc.mlcgames.party.PartyMenuStyle.*;

final class JobMenu implements InventoryHolder {
    private record Profile(String name, Material icon) {}

    private static Profile profile(String id) {
        return switch (id) {
            case "normal" -> new Profile("普通战士", Material.IRON_SWORD);
            case "tank" -> new Profile("重装坦克", Material.SHIELD);
            case "assassin" -> new Profile("刺客", Material.WIND_CHARGE);
            case "axe" -> new Profile("斧战士", Material.IRON_AXE);
            case "cactus" -> new Profile("仙人掌", Material.CACTUS);
            case "clock" -> new Profile("时钟师", Material.CLOCK);
            case "creeper" -> new Profile("苦力怕", Material.CREEPER_HEAD);
            case "feather" -> new Profile("羽翼使", Material.FEATHER);
            case "fire" -> new Profile("烈焰战士", Material.BLAZE_POWDER);
            case "fireball" -> new Profile("火球手", Material.FIRE_CHARGE);
            case "fisherman" -> new Profile("渔夫", Material.FISHING_ROD);
            case "giant" -> new Profile("巨人", Material.CARROT);
            case "haerkala" -> new Profile("哈尔克拉", Material.HONEY_BOTTLE);
            case "icarus" -> new Profile("伊卡洛斯", Material.ELYTRA);
            case "lianjinshu" -> new Profile("炼金术士", Material.BREWING_STAND);
            case "old" -> new Profile("古剑士", Material.GOLDEN_SWORD);
            case "scientist" -> new Profile("科学家", Material.REDSTONE);
            case "shooter" -> new Profile("射手", Material.BOW);
            case "small" -> new Profile("小不点", Material.POTATO);
            case "tp" -> new Profile("空间行者", Material.ENDER_PEARL);
            case "uma" -> new Profile("外星访客", Material.END_ROD);
            default -> new Profile(id, Material.NETHER_STAR);
        };
    }

    static String name(String id) { return profile(id).name(); }

    private final UUID viewer;
    private final Inventory inventory;
    private final Map<Integer, String> jobs = new HashMap<>();
    private final PartyPage<String> page;
    private final JobSelection selection;

    JobMenu(Player player, PartyConfig config, JobSelection selection, int requestedPage) {
        this.viewer = player.getUniqueId();
        this.selection = selection;
        page = PartyPage.of(selection.jobs(), requestedPage);
        String suffix = page.pages() == 1 ? "" : " · " + (page.index() + 1) + "/" + page.pages();
        inventory = Bukkit.createInventory(this, 54, text("职业乱斗 · 选择职业" + suffix, TITLE));
        frame(inventory);
        for (int i = 0; i < page.items().size(); i++) {
            String id = page.items().get(i);
            int slot = PartyPage.slot(i);
            jobs.put(slot, id);
            inventory.setItem(slot, card(config, id, id.equals(selection.choice(viewer))));
        }
        if (page.index() > 0) inventory.setItem(46, item(Material.SPECTRAL_ARROW, "上一页", MINT, List.of()));
        if (page.index() + 1 < page.pages()) inventory.setItem(52, item(Material.SPECTRAL_ARROW, "下一页", MINT, List.of()));
        updateConfirmation();
        updateClock();
    }

    void preview(PartyConfig config, String job) {
        String previous = selection.choice(viewer);
        if (job.equals(previous) || !selection.preview(viewer, job)) return;
        jobs.forEach((slot, id) -> {
            if (id.equals(previous) || id.equals(job)) inventory.setItem(slot, card(config, id, id.equals(job)));
        });
        updateConfirmation();
    }

    private void updateConfirmation() {
        String chosen = selection.choice(viewer);
        if (chosen == null) {
            inventory.setItem(49, item(Material.GRAY_DYE, "请选择职业", MUTED,
                    List.of(text("左键点击上方图标预选", BODY), text("未选择时默认使用" + name(selection.fallback()), MUTED))));
        } else {
            inventory.setItem(49, item(Material.EMERALD, "确认选择 · " + name(chosen), GOLD,
                    List.of(text("左键确认，整局锁定", MINT), text("确认前可以改选，超时保留预选", MUTED))));
        }
    }

    void updateClock() {
        inventory.setItem(4, item(Material.CLOCK, "选职剩余 " + selection.secondsLeft() + " 秒", GOLD,
                List.of(text("全员确认后进入开战倒计时", BODY), text("关窗后右键指南针可重新打开", MUTED))));
    }

    private static ItemStack card(PartyConfig config, String id, boolean selected) {
        Profile profile = profile(id);
        List<Component> lore = new ArrayList<>();
        lore.add(text("初始装备  ·  " + id, MUTED));
        List<Component> gear = new ArrayList<>();
        for (var row : config.rules.getMapList("kits." + id)) {
            String input = String.valueOf(row.get("input"));
            int bracket = input.indexOf('[');
            Material type = Material.matchMaterial((bracket < 0 ? input : input.substring(0, bracket)).trim());
            if (type == null || type.isAir() || !type.isItem()) continue;
            Component label = Component.translatable(type.translationKey());
            if (row.get("amount") instanceof Number amount && amount.intValue() > 1) {
                label = label.append(text(" ×" + amount.intValue(), GOLD));
            }
            gear.add(label);
        }
        for (int i = 0; i < gear.size(); i += 2) {
            Component line = text("", BODY).append(gear.get(i));
            if (i + 1 < gear.size()) line = line.append(text("  ·  ", MUTED)).append(gear.get(i + 1));
            lore.add(line);
        }
        switch (id) {
            case "fire" -> lore.add(text("被动  ·  抗火", GOLD));
            case "old" -> lore.add(text("被动  ·  缓慢 I", ERROR));
            case "uma" -> lore.add(text("被动  ·  缓降 I、跳跃提升 II", GOLD));
        }
        lore.add(Component.empty());
        lore.add(selected ? text("已预选 · 点击下方绿宝石确认", GOLD) : text("左键预选", MINT));
        ItemStack icon = item(profile.icon(), (selected ? "✓ " : "") + profile.name(), selected ? GOLD : MINT, lore);
        if (selected) icon.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return icon;
    }

    boolean belongsTo(Player player, JobSelection current) {
        return current == selection && viewer.equals(player.getUniqueId());
    }

    int page() { return page.index(); }
    String jobAt(int slot) { return jobs.get(slot); }
    int targetPage(int slot) {
        if (slot == 46 && page.index() > 0) return page.index() - 1;
        if (slot == 52 && page.index() + 1 < page.pages()) return page.index() + 1;
        return page.index();
    }

    @Override public Inventory getInventory() { return inventory; }
}
