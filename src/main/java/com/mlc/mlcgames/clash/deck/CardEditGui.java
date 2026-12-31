package com.mlc.mlcgames.clash.deck;

import com.mlc.mlcgames.clash.card.CardDefinition;
import com.mlc.mlcgames.clash.card.CardEnums.CardCategory;
import com.mlc.mlcgames.clash.card.CardRegistry;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 管理员隐藏卡牌数值编辑器（在选卡菜单中 Shift+左键打开，默认不在 Lore 中提示）。
 * 左键增加 / 右键减少，按住 Shift 放大 5 倍步长；修改立即写回 clash/cards.yml 并热更新。
 */
public final class CardEditGui {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int SLOT_BACK = 22;
    private static final int SLOT_CLOSE = 26;

    public record EditableField(String label, Material icon, String yamlPath,
                                double value, double step, double min, double max, boolean isInt) {}

    public static final class CardEditHolder implements InventoryHolder {
        private final String cardId;
        private final Map<Integer, EditableField> fields = new HashMap<>();

        public CardEditHolder(String cardId) {
            this.cardId = cardId;
        }

        public String cardId() { return cardId; }
        public Map<Integer, EditableField> fields() { return fields; }

        @Override
        public Inventory getInventory() { return null; }
    }

    private final JavaPlugin plugin;
    private final CardRegistry registry;
    private DeckBuilderGui returnGui;

    public CardEditGui(JavaPlugin plugin, CardRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
    }

    public void setReturnGui(DeckBuilderGui returnGui) {
        this.returnGui = returnGui;
    }

    public void open(Player player, String cardId) {
        CardDefinition card = registry.get(cardId);
        if (card == null) {
            player.sendMessage(MM.deserialize("<red>找不到卡牌: " + cardId + "</red>"));
            return;
        }
        CardEditHolder holder = new CardEditHolder(cardId);
        Inventory inv = Bukkit.createInventory(holder, 27,
                MM.deserialize("<dark_red><bold>数值调整:</bold></dark_red> <gold>" + card.name() + "</gold>"));
        render(inv, holder, card);
        player.openInventory(inv);
    }

    public void render(Inventory inv, CardEditHolder holder, CardDefinition card) {
        inv.clear();
        holder.fields().clear();

        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray> </dark_gray>", List.of());
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);

        List<EditableField> list = buildFields(card, registry);
        int slot = 0;
        for (EditableField f : list) {
            if (slot >= 18) break;
            holder.fields().put(slot, f);
            String valStr = f.isInt() ? String.valueOf((int) Math.round(f.value()))
                    : String.format(Locale.ROOT, "%.2f", f.value());
            String stepStr = f.isInt() ? String.valueOf((int) Math.round(f.step()))
                    : String.format(Locale.ROOT, "%.2f", f.step());
            inv.setItem(slot++, item(f.icon(),
                    "<yellow>" + f.label() + ": <aqua>" + valStr + "</aqua></yellow>",
                    List.of(
                            "<gray>范围: <white>" + f.min() + " ~ " + f.max() + "</white></gray>",
                            "<green>[左键 +" + stepStr + "]</green>  <red>[右键 -" + stepStr + "]</red>",
                            "<gold>[Shift+左/右 步长 ×5]</gold>",
                            "<dark_gray>实时写入 clash/cards.yml 并热更新</dark_gray>"
                    )));
        }

        inv.setItem(SLOT_BACK, item(Material.ARROW, "<yellow>返回选卡菜单</yellow>", List.of()));
        inv.setItem(SLOT_CLOSE, item(Material.BARRIER, "<red>关闭</red>", List.of()));
    }

    public void handleClick(Player player, Inventory inv, CardEditHolder holder, int slot, ClickType click) {
        if (!player.hasPermission("mlcgames.clash.admin")) {
            player.closeInventory();
            return;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return;
        }
        if (slot == SLOT_BACK) {
            if (returnGui != null) returnGui.open(player);
            else player.closeInventory();
            return;
        }
        EditableField f = holder.fields().get(slot);
        if (f == null) return;

        double mult = click.isShiftClick() ? 5.0 : 1.0;
        double delta = (click.isRightClick() ? -f.step() : f.step()) * mult;
        double next = Math.clamp(f.value() + delta, f.min(), f.max());
        Object stored = f.isInt() ? (int) Math.round(next) : Math.round(next * 100.0) / 100.0;

        if (f.yamlPath().startsWith("internal-units.")) {
            registry.updateYamlValue(plugin, f.yamlPath(), stored);
        } else if (f.yamlPath().startsWith("trait:")) {
            // 格式: trait:<section>:<traitType>:<fieldKey>
            String[] parts = f.yamlPath().split(":", 4);
            if (parts.length == 4) {
                registry.updateTraitValue(plugin, holder.cardId(), parts[1], parts[2], parts[3], stored);
            }
        } else {
            registry.updateCardValue(plugin, holder.cardId(), f.yamlPath(), stored);
        }
        CardDefinition updated = registry.get(holder.cardId());
        if (updated != null) {
            render(inv, holder, updated);
        }
    }

    private static List<EditableField> buildFields(CardDefinition c, CardRegistry registry) {
        List<EditableField> list = new ArrayList<>();
        list.add(new EditableField("费用", Material.EXPERIENCE_BOTTLE, "cost", c.cost(), 1, 1, 10, true));

        if (c.category() == CardCategory.UNIT && c.unit() != null) {
            var u = c.unit();
            list.add(new EditableField("生命值", Material.GOLDEN_APPLE, "unit.hp", u.hp(), 25, 10, 20000, true));
            list.add(new EditableField("伤害", Material.IRON_SWORD, "unit.damage", u.damage(), 10, 0, 5000, true));
            list.add(new EditableField("攻击间隔(s)", Material.CLOCK, "unit.attack-interval", u.attackIntervalSec(), 0.1, 0.2, 10.0, false));
            list.add(new EditableField("射程(格)", Material.BOW, "unit.range", u.range(), 0.2, 0.5, 32.0, false));
            list.add(new EditableField("移速(格/s)", Material.FEATHER, "unit.move-speed", u.moveSpeed(), 0.1, 0.5, 8.0, false));
            list.add(new EditableField("数量", Material.EGG, "unit.count", u.count(), 1, 1, 20, true));
            list.add(new EditableField("体型缩放", Material.SLIME_BALL, "unit.scale", u.scale(), 0.05, 0.3, 3.0, false));
            list.add(new EditableField("溅射半径", Material.TNT, "unit.splash-radius", u.splashRadius(), 0.2, 0.0, 6.0, false));
        } else if (c.category() == CardCategory.BUILDING && c.building() != null) {
            var b = c.building();
            list.add(new EditableField("生命值", Material.GOLDEN_APPLE, "building.hp", b.hp(), 50, 50, 20000, true));
            list.add(new EditableField("持续时间(s)", Material.CLOCK, "building.lifetime", b.lifetimeSec(), 5, 5, 180, true));
            list.add(new EditableField("伤害", Material.IRON_SWORD, "building.damage", b.damage(), 10, 0, 2000, true));
            list.add(new EditableField("攻击间隔(s)", Material.REPEATER, "building.attack-interval", b.attackIntervalSec(), 0.1, 0.0, 10.0, false));
            list.add(new EditableField("射程(格)", Material.BOW, "building.range", b.range(), 0.2, 0.0, 32.0, false));
            list.add(new EditableField("溅射半径", Material.TNT, "building.splash-radius", b.splashRadius(), 0.2, 0.0, 6.0, false));
            var spawner = b.findTrait("SPAWNER");
            if (spawner != null) {
                list.add(new EditableField("产兵数量", Material.EGG, "trait:building:SPAWNER:count",
                        spawner.integer("count", 1), 1, 1, 12, true));
                list.add(new EditableField("产兵间隔(s)", Material.HOPPER, "trait:building:SPAWNER:interval",
                        spawner.dbl("interval", 5.0), 0.5, 1.0, 30.0, false));
                String uid = spawner.str("unit-id", null);
                var su = registry.internalUnit(uid);
                if (su != null) {
                    String prefix = "internal-units." + uid + ".";
                    list.add(new EditableField("召唤物生命", Material.GOLDEN_APPLE, prefix + "hp", su.hp(), 20, 10, 10000, true));
                    list.add(new EditableField("召唤物伤害", Material.NETHERITE_SWORD, prefix + "damage", su.damage(), 10, 0, 2000, true));
                    list.add(new EditableField("召唤物攻速(s)", Material.REPEATER, prefix + "attack-interval", su.attackIntervalSec(), 0.1, 0.2, 10.0, false));
                    list.add(new EditableField("召唤物移速", Material.FEATHER, prefix + "move-speed", su.moveSpeed(), 0.1, 0.5, 8.0, false));
                    list.add(new EditableField("召唤物缩放", Material.SLIME_BALL, prefix + "scale", su.scale(), 0.05, 0.3, 3.0, false));
                }
            }
            var death = b.findTrait("DEATH_EFFECT");
            if (death != null && death.str("unit-id", null) != null) {
                list.add(new EditableField("亡语产兵数", Material.BONE, "trait:building:DEATH_EFFECT:count",
                        death.integer("count", 1), 1, 0, 12, true));
            }
        } else if (c.category() == CardCategory.SPELL && c.spell() != null) {
            var s = c.spell();
            list.add(new EditableField("单位伤害", Material.IRON_SWORD, "spell.damage", s.damage(), 20, 0, 5000, true));
            list.add(new EditableField("主塔伤害", Material.BRICKS, "spell.tower-damage", s.towerDamage(), 10, 0, 2000, true));
            list.add(new EditableField("作用半径", Material.ENDER_PEARL, "spell.radius", s.radius(), 0.2, 0.5, 10.0, false));
            list.add(new EditableField("持续时间(s)", Material.CLOCK, "spell.duration", s.durationSeconds(), 0.5, 0.0, 30.0, false));
            if (s.flightSeconds() > 0) {
                list.add(new EditableField("飞行时间(s)", Material.ELYTRA, "spell.flight-seconds", s.flightSeconds(), 0.1, 0.2, 5.0, false));
            }
            if (s.knockback() > 0) {
                list.add(new EditableField("击退力度", Material.PISTON, "spell.knockback", s.knockback(), 0.2, 0.0, 8.0, false));
            }
            if (s.pullStrength() > 0) {
                list.add(new EditableField("拉扯力度", Material.WIND_CHARGE, "spell.pull-strength", s.pullStrength(), 0.2, 0.0, 5.0, false));
            }
            if (s.allyRageBoost() > 0) {
                list.add(new EditableField("狂暴加速", Material.DRAGON_BREATH, "spell.ally-rage-boost", s.allyRageBoost(), 0.05, 0.05, 2.0, false));
            }
            list.add(new EditableField("眩晕(s)", Material.LIGHTNING_ROD, "spell.stun-seconds", s.stunSeconds(), 0.1, 0.0, 5.0, false));
            list.add(new EditableField("冻结(s)", Material.BLUE_ICE, "spell.freeze-seconds", s.freezeSeconds(), 0.5, 0.0, 10.0, false));
            if (s.summonCount() > 0 && s.summonUnitId() != null && !s.summonUnitId().isBlank()) {
                String uid = s.summonUnitId();
                list.add(new EditableField("召唤数量", Material.EGG, "spell.summon-count", s.summonCount(), 1, 1, 30, true));
                var su = registry.internalUnit(uid);
                if (su != null) {
                    String prefix = "internal-units." + uid + ".";
                    list.add(new EditableField("召唤物生命", Material.GOLDEN_APPLE, prefix + "hp", su.hp(), 20, 10, 10000, true));
                    list.add(new EditableField("召唤物伤害", Material.NETHERITE_SWORD, prefix + "damage", su.damage(), 10, 0, 2000, true));
                    list.add(new EditableField("召唤物攻速(s)", Material.REPEATER, prefix + "attack-interval", su.attackIntervalSec(), 0.1, 0.2, 10.0, false));
                    list.add(new EditableField("召唤物移速", Material.FEATHER, prefix + "move-speed", su.moveSpeed(), 0.1, 0.5, 8.0, false));
                    list.add(new EditableField("召唤物缩放", Material.SLIME_BALL, prefix + "scale", su.scale(), 0.05, 0.3, 3.0, false));
                }
            }
        }
        return list;
    }

    private static ItemStack item(Material mat, String name, List<String> loreLines) {
        ItemStack stack = new ItemStack(mat);
        stack.setData(DataComponentTypes.ITEM_NAME, MM.deserialize(name).decoration(TextDecoration.ITALIC, false));
        if (!loreLines.isEmpty()) {
            List<Component> lore = new ArrayList<>(loreLines.size());
            for (String s : loreLines) lore.add(MM.deserialize(s).decoration(TextDecoration.ITALIC, false));
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        }
        return stack;
    }
}
