package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.card.CardDefinition.EquipmentSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Bee;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Shulker;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.Locale;

/**
 * 实体外观配置、体型缩放、队色装备佩戴、MC 原生生物强制避坑清单与事件驱动血条刷新。
 */
public final class UnitVisualConfigurator {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private UnitVisualConfigurator() {}

    public static void configure(LivingEntity entity, TeamSide team, double scale, boolean baby, int slimeSize,
                                 EquipmentSpec equipment, boolean coreBuildingEntity) {
        // 1. 通用禁干扰
        entity.setPersistent(false);
        entity.setRemoveWhenFarAway(false);
        entity.setCanPickupItems(false);
        entity.setCollidable(false);
        entity.setSilent(coreBuildingEntity);
        if (entity instanceof Mob mob) {
            mob.setAI(false); // 全部寻路与攻击由模块内部 ClashUnitGoal 精确驱动，杜绝原版随机行为
            mob.setGravity(false); // 高度由 ClashUnitGoal.resolveGroundY 精确贴合方块表面，防止陷地/抖动
        }

        // 2. 先设定原版幼年/史莱姆尺寸，再应用 Attribute.SCALE，确保碰撞箱与乘客血条挂点准确
        if (baby) {
            if (entity instanceof Zombie z) z.setBaby();
            else if (entity instanceof Ageable a) a.setBaby();
        }
        if (entity instanceof Slime slime && slimeSize > 0) {
            slime.setSize(slimeSize);
        }

        // 3. 体型缩放 Attribute.SCALE
        AttributeInstance scaleAttr = entity.getAttribute(Attribute.SCALE);
        if (scaleAttr != null && scale > 0) {
            scaleAttr.setBaseValue(scale);
        }

        // 4. MC 原生生物强制避坑清单 (§5.1)
        if (entity instanceof PiglinAbstract piglin) {
            piglin.setImmuneToZombification(true);
        }
        if (entity instanceof Hoglin hoglin) {
            hoglin.setImmuneToZombification(true);
        }
        if (entity instanceof Warden warden) {
            warden.setInvulnerable(false);
        }
        if (entity instanceof Guardian) {
            entity.setGravity(false);
            entity.setRemainingAir(entity.getMaximumAir());
        }
        if (entity instanceof ElderGuardian) {
            entity.setGravity(false);
            entity.setRemainingAir(entity.getMaximumAir());
        }
        if (entity instanceof Shulker shulker) {
            shulker.setColor(team.dyeColor());
            shulker.setGravity(false);
        }
        if (entity instanceof Enderman) {
            entity.setGravity(false);
        }
        if (entity instanceof Bee bee) {
            bee.setAnger(999999);
            bee.setHasStung(false);
            bee.setGravity(false);
        }
        if (entity instanceof org.bukkit.entity.Horse horse) {
            horse.setTamed(true);
            horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
        }
        if (entity instanceof org.bukkit.entity.Panda panda) {
            panda.setMainGene(org.bukkit.entity.Panda.Gene.AGGRESSIVE);
            panda.setHiddenGene(org.bukkit.entity.Panda.Gene.AGGRESSIVE);
        }
        if (entity instanceof MagmaCube) {
            // 原版 AI 与死亡分裂均已由模块接管/拦截
        }

        // 5. 装备与防掉落
        if (equipment != null) {
            applyEquipment(entity, team, equipment);
        }
        if (coreBuildingEntity) {
            entity.setInvulnerable(true);
            entity.setGravity(false);
        }
    }

    public static void applyEquipment(LivingEntity entity, TeamSide team, EquipmentSpec spec) {
        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return;
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setItemInMainHandDropChance(0f);
        eq.setItemInOffHandDropChance(0f);

        Color leather = team.leatherColor();
        if (spec.helmet() != null) eq.setHelmet(resolveItem(spec.helmet(), leather, false));
        if (spec.chest() != null) eq.setChestplate(resolveItem(spec.chest(), leather, false));
        if (spec.legs() != null) eq.setLeggings(resolveItem(spec.legs(), leather, false));
        if (spec.boots() != null) eq.setBoots(resolveItem(spec.boots(), leather, false));
        if (spec.mainHand() != null) eq.setItemInMainHand(resolveItem(spec.mainHand(), leather, spec.glintMainHand()));
        if (spec.offHand() != null) eq.setItemInOffHand(resolveItem(spec.offHand(), leather, false));
    }

    /**
     * 创建直接挂载于坐骑 mount（1 级乘客，避免 HOGLIN→PIGLIN→TextDisplay 二级嵌套导致血条不显示）的 TextDisplay 血条。
     * 有骑手时自动将 yOffset 抬高至骑手头盔上方。
     */
    public static org.bukkit.entity.TextDisplay spawnHealthDisplay(LivingEntity mount, LivingEntity passenger) {
        if (mount == null || !mount.isValid()) return null;
        mount.setCustomNameVisible(false);
        if (passenger != null) passenger.setCustomNameVisible(false);
        float yOffset = (passenger != null && passenger.isValid())
                ? (float) Math.max(1.5, passenger.getHeight() + 0.25)
                : 0.35f;
        org.bukkit.entity.TextDisplay td = mount.getWorld().spawn(
                mount.getLocation().add(0, mount.getHeight() + yOffset, 0),
                org.bukkit.entity.TextDisplay.class,
                d -> {
                    d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                    d.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
                    d.setSeeThrough(true);
                    d.setShadowed(true);
                    d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
                    d.setViewRange(2.0f);
                    d.setTransformation(new org.bukkit.util.Transformation(
                            new org.joml.Vector3f(0.0f, yOffset, 0.0f),
                            new org.joml.AxisAngle4f(),
                            new org.joml.Vector3f(0.82f, 0.82f, 0.82f),
                            new org.joml.AxisAngle4f()
                    ));
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                }
        );
        mount.addPassenger(td);
        return td;
    }

    public static void updateHealthBar(org.bukkit.entity.TextDisplay hpDisplay, TeamSide team,
                                       double hp, double maxHp, double shield, double maxShield) {
        if (hpDisplay == null || !hpDisplay.isValid()) return;
        hpDisplay.text(MM.deserialize(formatHealthBar(team, hp, maxHp, shield)));
    }

    public static void updateHealthBar(LivingEntity entity, TeamSide team, double hp, double maxHp,
                                       double shield, double maxShield) {
        if (entity == null || !entity.isValid()) return;
        entity.customName(MM.deserialize(formatHealthBar(team, hp, maxHp, shield)));
        entity.setCustomNameVisible(true);
    }

    private static String formatHealthBar(TeamSide team, double hp, double maxHp, double shield) {
        double ratio = maxHp > 0 ? Math.clamp(hp / maxHp, 0.0, 1.0) : 0.0;
        int filled = (int) Math.round(ratio * 6);
        String shieldText = shield > 0.5 ? String.format(Locale.ROOT, "<aqua>🛡%.0f</aqua> ", shield) : "";
        return team.miniMessageTag() + "■ " + shieldText
                + team.miniMessageTag() + "▌".repeat(filled)
                + "<dark_gray>" + "▌".repeat(6 - filled) + "</dark_gray>"
                + " <white>" + Math.round(Math.max(0, hp)) + "</white>";
    }

    private static ItemStack resolveItem(String token, Color leather, boolean glint) {
        if (token == null || token.isBlank()) return null;
        ItemStack stack = switch (token.toUpperCase()) {
            case "TEAM_LEATHER_HELMET" -> dyed(Material.LEATHER_HELMET, leather);
            case "TEAM_LEATHER_CHESTPLATE" -> dyed(Material.LEATHER_CHESTPLATE, leather);
            case "TEAM_LEATHER_LEGGINGS" -> dyed(Material.LEATHER_LEGGINGS, leather);
            case "TEAM_LEATHER_BOOTS" -> dyed(Material.LEATHER_BOOTS, leather);
            default -> {
                Material m = Material.matchMaterial(token);
                yield m != null ? new ItemStack(m) : null;
            }
        };
        if (stack != null && glint) {
            stack.addUnsafeEnchantment(Enchantment.UNBREAKING, 1);
        }
        return stack;
    }

    private static ItemStack dyed(Material mat, Color color) {
        ItemStack stack = new ItemStack(mat);
        if (stack.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(color);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
