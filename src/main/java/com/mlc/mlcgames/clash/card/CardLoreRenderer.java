package com.mlc.mlcgames.clash.card;

import com.mlc.mlcgames.clash.card.CardDefinition.BuildingSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.SpellSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.TraitSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.UnitSpec;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 数据驱动卡牌物品与详细属性 Lore 渲染器（配卡菜单 & 局内手牌通用）。 */
public final class CardLoreRenderer {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public enum RenderMode {
        MENU_SELECTED,
        MENU_UNSELECTED,
        HAND_READY,
        HAND_NO_ELIXIR,
        NEXT_PREVIEW
    }

    private final NamespacedKey cardIdKey;

    public CardLoreRenderer(NamespacedKey cardIdKey) {
        this.cardIdKey = cardIdKey;
    }

    public ItemStack render(CardDefinition card, RenderMode mode) {
        int displayCost = Math.clamp(card.cost(), 1, 64);
        ItemStack item = new ItemStack(card.icon());
        // 确保武器/护甲/图腾等默认堆叠上限为 1 的原版图标也能正确显示费用堆叠数字
        if (item.getMaxStackSize() < displayCost) {
            item.setData(DataComponentTypes.MAX_STACK_SIZE, Math.max(10, displayCost));
        }
        item.setAmount(displayCost);
        boolean affordable = mode != RenderMode.HAND_NO_ELIXIR;
        String costColor = affordable ? "<aqua>" : "<red>";
        String costEnd = affordable ? "</aqua>" : "</red>";
        Component name = noItalic(MM.deserialize(
                costColor + "[" + card.cost() + "费]" + costEnd + " <gold><bold>" + card.name() + "</bold></gold>"
        ));
        item.setData(DataComponentTypes.ITEM_NAME, name);
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,
                mode == RenderMode.MENU_SELECTED || mode == RenderMode.HAND_READY);

        List<Component> lore = new ArrayList<>();
        switch (card.category()) {
            case UNIT -> appendUnitLore(lore, card.unit());
            case BUILDING -> appendBuildingLore(lore, card.building());
            case SPELL -> appendSpellLore(lore, card.spell());
        }
        if (card.note() != null && !card.note().isBlank()) {
            lore.add(line("<dark_aqua>✦ 特性: <gray>" + card.note() + "</gray></dark_aqua>"));
        }
        lore.add(Component.empty());
        lore.add(switch (mode) {
            case MENU_SELECTED -> line("<green>[✔ 已在卡组中 · 点击移出]</green>");
            case MENU_UNSELECTED -> line("<yellow>[+ 点击加入卡组]</yellow>");
            case HAND_READY -> line("<green>[右键地面释放]</green>");
            case HAND_NO_ELIXIR -> line("<red>[圣水不足 · 需要 " + card.cost() + " 费]</red>");
            case NEXT_PREVIEW -> line("<gray>[下一张预告]</gray>");
        });

        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        item.editMeta(meta -> meta.getPersistentDataContainer().set(cardIdKey, PersistentDataType.STRING, card.id()));
        return item;
    }

    public String readCardId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(cardIdKey, PersistentDataType.STRING);
    }

    private void appendUnitLore(List<Component> lore, UnitSpec u) {
        if (u == null) return;
        lore.add(line("<gray>类型: <white>部队</white> / <aqua>" + u.layer().label() + "</aqua> / <yellow>" + u.target().label() + "</yellow></gray>"));
        if (u.count() > 1) {
            lore.add(line("<gray>数量: <white>×" + u.count() + "</white></gray>"));
        }
        double shield = u.shieldHp();
        String hpText = shield > 0
                ? String.format(Locale.ROOT, "%.0f</green> <aqua>+ 🛡 %.0f 护盾</aqua>", u.hp(), shield)
                : String.format(Locale.ROOT, "%.0f</green>", u.hp());
        lore.add(line("<gray>生命值: <green>❤ " + hpText + "</gray>"));

        double dps = u.attackIntervalSec() > 0 ? u.damage() / u.attackIntervalSec() : 0;
        TraitSpec burst = u.traits().stream().filter(t -> "BURST_FIRE".equalsIgnoreCase(t.type())).findFirst().orElse(null);
        if (burst != null) {
            int shots = burst.integer("shots", 3);
            double burstDps = (u.damage() * shots) / Math.max(0.1, u.attackIntervalSec());
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>伤害: <red>⚔ %.0f×%d</red> <dark_gray>(%.1fs / DPS %.0f)</dark_gray></gray>",
                    u.damage(), shots, u.attackIntervalSec(), burstDps)));
        } else {
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>伤害: <red>⚔ %.0f</red> <dark_gray>(%.1fs / DPS %.0f)</dark_gray></gray>",
                    u.damage(), u.attackIntervalSec(), dps)));
        }
        String rangeStr = String.format(Locale.ROOT, "%.1f 格", u.range());
        if (u.splashRadius() > 0) {
            rangeStr += String.format(Locale.ROOT, " <dark_gray>(溅射 %.1f)</dark_gray>", u.splashRadius());
        }
        lore.add(line("<gray>射程: <white>" + rangeStr + "</white></gray>"));
        lore.add(line(String.format(Locale.ROOT, "<gray>移速: <white>%.1f 格/秒</white></gray>", u.moveSpeed())));
        TraitSpec charge = u.traits().stream().filter(t -> "CHARGE_DASH".equalsIgnoreCase(t.type())).findFirst().orElse(null);
        if (charge != null) {
            lore.add(line(String.format(Locale.ROOT,
                    "<gold>冲锋: 蓄力 %.1fs → 移速×%.2f / 首击×%.1f</gold>",
                    charge.dbl("charge-seconds", 1.8),
                    charge.dbl("speed-multiplier", 1.85),
                    charge.dbl("damage-multiplier", 2.0))));
        }
    }

    private void appendBuildingLore(List<Component> lore, BuildingSpec b) {
        if (b == null) return;
        TraitSpec elixirGen = b.findTrait("ELIXIR_GENERATOR");
        TraitSpec spawner = b.findTrait("SPAWNER");
        TraitSpec ramp = b.findTrait("RAMP_UP_BEAM");
        String subType = elixirGen != null ? "专属回费" : spawner != null ? "产兵建筑" : "防御建筑";

        lore.add(line("<gray>类型: <white>建筑</white> / <gold>" + subType + "</gold></gray>"));
        lore.add(line(String.format(Locale.ROOT, "<gray>生命值: <green>❤ %.0f</green></gray>", b.hp())));
        lore.add(line(String.format(Locale.ROOT, "<gray>持续时间: <white>⏱ %.0fs</white></gray>", b.lifetimeSec())));
        if (ramp != null) {
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>递增激光: <red>⚔ %.0f → %.0f → %.0f</red> <dark_gray>(每%.1fs)</dark_gray></gray>",
                    ramp.dbl("tier1", 35), ramp.dbl("tier2", 110), ramp.dbl("tier3", 340), b.attackIntervalSec())));
            lore.add(line(String.format(Locale.ROOT, "<gray>射程: <white>%.1f 格</white> / <yellow>%s</yellow></gray>", b.range(), b.target().label())));
        } else if (b.damage() > 0 && b.attackIntervalSec() > 0) {
            double dps = b.damage() / b.attackIntervalSec();
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>伤害: <red>⚔ %.0f</red> <dark_gray>(%.1fs / DPS %.0f)</dark_gray></gray>",
                    b.damage(), b.attackIntervalSec(), dps)));
            lore.add(line(String.format(Locale.ROOT, "<gray>射程: <white>%.1f 格</white> / <yellow>%s</yellow></gray>", b.range(), b.target().label())));
        }
        TraitSpec minRange = b.findTrait("MIN_RANGE");
        if (minRange != null && minRange.dbl("min", 0) > 0) {
            lore.add(line(String.format(Locale.ROOT, "<yellow>近身盲区: %.1f 格内不攻击</yellow>", minRange.dbl("min", 3.5))));
        }
        if (spawner != null) {
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>产兵: <white>每 %.1fs 召唤 %d 只</white></gray>",
                    spawner.dbl("interval", 3.5), spawner.integer("count", 1))));
        }
        if (elixirGen != null) {
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>回费: <aqua>每 %.1fs +%d 圣水</aqua> <dark_gray>(被毁 +%d)</dark_gray></gray>",
                    elixirGen.dbl("interval", 8.5), elixirGen.integer("amount", 1), elixirGen.integer("death-bonus", 1))));
            lore.add(line("<yellow>⚠ 仅对建造者本人生效</yellow>"));
        }
    }

    private void appendSpellLore(List<Component> lore, SpellSpec s) {
        if (s == null) return;
        lore.add(line("<gray>类型: <white>法术</white> / <light_purple>" + s.kind().label() + "</light_purple></gray>"));
        if (s.kind() == CardEnums.SpellKind.LINE_ROLL) {
            lore.add(line(String.format(Locale.ROOT, "<gray>作用范围: <white>%.1f × %.1f 格</white></gray>", s.width(), s.length())));
        } else {
            lore.add(line(String.format(Locale.ROOT, "<gray>作用范围: <white>半径 %.1f 格</white></gray>", s.radius())));
        }
        if (s.summonCount() > 0 && s.summonUnitId() != null) {
            if (s.durationSeconds() > 0.01) {
                double gap = s.durationSeconds() / Math.max(1, s.summonCount());
                lore.add(line(String.format(Locale.ROOT,
                        "<gray>持续召唤: <white>共 %d 只</white> <dark_gray>(约 %.2fs/只，全场可放)</dark_gray></gray>",
                        s.summonCount(), gap)));
            } else {
                lore.add(line(String.format(Locale.ROOT,
                        "<gray>落地召唤: <white>%d 只</white> <dark_gray>(全场可放)</dark_gray></gray>",
                        s.summonCount())));
            }
        }
        if (s.durationSeconds() > 0 && s.damage() > 0) {
            double perSec = s.damage() / s.durationSeconds();
            lore.add(line(String.format(Locale.ROOT,
                    "<gray>单位伤害: <red>⚔ %.0f</red> <dark_gray>(%.0f/s × %.1fs)</dark_gray></gray>",
                    s.damage(), perSec, s.durationSeconds())));
        } else if (s.damage() > 0) {
            lore.add(line(String.format(Locale.ROOT, "<gray>单位伤害: <red>⚔ %.0f</red></gray>", s.damage())));
        }
        if (s.towerDamage() > 0) {
            lore.add(line(String.format(Locale.ROOT, "<gray>主防御塔伤害: <gold>🏰 %.0f</gold></gray>", s.towerDamage())));
        }
        if (s.buildingMultiplier() > 1.01) {
            lore.add(line(String.format(Locale.ROOT, "<yellow>对部署建筑伤害: %.0f%% (%.0f)</yellow>",
                    s.buildingMultiplier() * 100.0, s.damage() * s.buildingMultiplier())));
        }
        List<String> fx = new ArrayList<>();
        if (s.stunSeconds() > 0) fx.add(String.format(Locale.ROOT, "眩晕 %.1fs", s.stunSeconds()));
        if (s.freezeSeconds() > 0) fx.add(String.format(Locale.ROOT, "冻结 %.1fs", s.freezeSeconds()));
        if (s.slowSeconds() > 0 && s.slowRatio() > 0) fx.add(String.format(Locale.ROOT, "减速 %.0f%%", s.slowRatio() * 100));
        if (s.knockback() > 0) fx.add("击退");
        if (s.pullStrength() > 0) fx.add("牵引");
        if (s.allyRageBoost() > 0) fx.add(String.format(Locale.ROOT, "友军狂暴 +%.0f%%", s.allyRageBoost() * 100));
        if (s.kind() == CardEnums.SpellKind.HIGHEST_HP_STRIKE) fx.add("最高血量 " + s.targets() + " 目标");
        if (!fx.isEmpty()) {
            lore.add(line("<gray>附加效果: <aqua>" + String.join(" / ", fx) + "</aqua></gray>"));
        }
    }

    private static Component line(String mini) {
        return noItalic(MM.deserialize(mini));
    }

    private static Component noItalic(Component c) {
        return c.decoration(TextDecoration.ITALIC, false);
    }
}
