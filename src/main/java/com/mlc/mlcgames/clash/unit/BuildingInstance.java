package com.mlc.mlcgames.clash.unit;

import com.mlc.mlcgames.clash.card.CardDefinition.BlockPartSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.BuildingSpec;
import com.mlc.mlcgames.clash.card.CardDefinition.TraitSpec;
import com.mlc.mlcgames.clash.state.TeamSide;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 复合部署建筑实例（「BlockDisplay 底座 + 核心生物 + 头顶 TextDisplay」）。
 * 不修改任何真实世界方块；支持 LIFETIME_DECAY、SPAWNER、RAMP_UP_BEAM、ELIXIR_GENERATOR（仅主人）。
 */
public final class BuildingInstance {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final UUID id = UUID.randomUUID();
    private final UUID ownerUuid;
    private final String ownerName;
    private final TeamSide team;
    private final String cardId;
    private final String cardName;
    private final BuildingSpec spec;
    private final Location location;
    private final List<BlockDisplay> displays = new ArrayList<>();
    private LivingEntity coreEntity;
    private org.bukkit.entity.Interaction interactBox;
    private TextDisplay hpDisplay;

    private double hp;
    private final double maxHp;
    private int lifetimeTicks;
    private final int maxLifetimeTicks;
    private boolean alive = true;

    private int attackCooldownTicks;
    private int spawnerCooldownTicks;
    private int elixirCooldownTicks;
    private int elixirRemainingTicks;
    private int stunTicks;
    private int freezeTicks;
    private int rageTicks;
    private double rageBoost;

    // 远古熔岩塔递增激光状态
    private UUID beamTargetId;
    private int beamDurationTicks;

    public BuildingInstance(UUID ownerUuid, String ownerName, TeamSide team,
                            String cardId, String cardName, BuildingSpec spec, Location location) {
        this.ownerUuid = ownerUuid;
        this.ownerName = ownerName;
        this.team = team;
        this.cardId = cardId;
        this.cardName = cardName;
        this.spec = spec;
        this.location = location.clone();
        this.maxHp = spec.hp();
        this.hp = maxHp;
        this.maxLifetimeTicks = Math.max(20, (int) Math.round(spec.lifetimeSec() * 20.0));
        this.lifetimeTicks = maxLifetimeTicks;

        TraitSpec spawner = spec.findTrait("SPAWNER");
        if (spawner != null) {
            this.spawnerCooldownTicks = (int) Math.round(spawner.dbl("interval", 3.5) * 20.0);
        }
        TraitSpec gen = spec.findTrait("ELIXIR_GENERATOR");
        if (gen != null) {
            this.elixirCooldownTicks = (int) Math.round(gen.dbl("interval", 8.5) * 20.0);
            this.elixirRemainingTicks = gen.integer("max-ticks", 7);
        }
    }

    public void spawn() {
        World world = location.getWorld();
        if (world == null) return;
        for (BlockPartSpec part : spec.baseBlocks()) {
            Material mat = resolveMaterial(part.materialToken(), team);
            Location partLoc = location.clone().add(part.dx() - part.sx() * 0.5, part.dy(), part.dz() - part.sz() * 0.5);
            BlockDisplay bd = world.spawn(partLoc, BlockDisplay.class, d -> {
                d.setBlock(mat.createBlockData());
                d.setTransformation(new Transformation(
                        new Vector3f(0, 0, 0),
                        new AxisAngle4f(),
                        new Vector3f(part.sx(), part.sy(), part.sz()),
                        new AxisAngle4f()
                ));
                d.setPersistent(false);
                d.setInvulnerable(true);
            });
            displays.add(bd);
        }

        if (spec.coreEntity() != null) {
            Location coreLoc = location.clone().add(0, spec.coreOffsetY(), 0);
            var spawned = world.spawnEntity(coreLoc, spec.coreEntity());
            if (spawned instanceof LivingEntity living) {
                UnitVisualConfigurator.configure(living, team, spec.coreScale(), false, 1, null, true);
                this.coreEntity = living;
            }
        }
        // 为所有有攻击范围的建筑（含无 core-entity 的迫击炮）挂载隐形 Interaction，方便右键查看射程圈
        if (spec.range() > 0) {
            interactBox = world.spawn(location, org.bukkit.entity.Interaction.class, box -> {
                box.setInteractionWidth((float) Math.max(1.2, spec.radius() * 1.4));
                box.setInteractionHeight((float) Math.max(1.8, spec.coreOffsetY() + 0.8));
                box.setResponsive(false);
                box.setPersistent(false);
                box.setInvulnerable(true);
            });
        }

        Location textLoc = location.clone().add(0, spec.coreOffsetY() + 1.5, 0);
        hpDisplay = world.spawn(textLoc, TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setBackgroundColor(Color.fromARGB(100, 0, 0, 0));
            td.setPersistent(false);
            td.setInvulnerable(true);
        });
        updateDisplay();
    }

    private static Material resolveMaterial(String token, TeamSide team) {
        if ("TEAM_CONCRETE".equalsIgnoreCase(token)) return team.concreteMaterial();
        Material m = Material.matchMaterial(token);
        return (m != null && m.isBlock()) ? m : Material.STONE_BRICKS;
    }

    public UUID id() { return id; }
    public UUID ownerUuid() { return ownerUuid; }
    public String ownerName() { return ownerName; }
    public TeamSide team() { return team; }
    public String cardId() { return cardId; }
    public String cardName() { return cardName; }
    public BuildingSpec spec() { return spec; }
    public Location location() { return location; }
    public LivingEntity coreEntity() { return coreEntity; }
    public boolean ownsInteractEntity(org.bukkit.entity.Entity e) {
        return e != null && (e.equals(coreEntity) || e.equals(interactBox));
    }
    public boolean isAlive() { return alive; }
    public double hp() { return hp; }
    public double maxHp() { return maxHp; }
    public double radius() { return spec.radius(); }

    public double distanceTo(Location other) {
        return Math.max(0.0, Math.hypot(location.getX() - other.getX(), location.getZ() - other.getZ()) - spec.radius());
    }

    public int attackCooldownTicks() { return attackCooldownTicks; }
    public void setAttackCooldownTicks(int v) { this.attackCooldownTicks = Math.max(0, v); }
    public int spawnerCooldownTicks() { return spawnerCooldownTicks; }
    public void setSpawnerCooldownTicks(int v) { this.spawnerCooldownTicks = Math.max(0, v); }
    public int elixirCooldownTicks() { return elixirCooldownTicks; }
    public void setElixirCooldownTicks(int v) { this.elixirCooldownTicks = Math.max(0, v); }
    public int elixirRemainingTicks() { return elixirRemainingTicks; }
    public void decElixirRemaining() { this.elixirRemainingTicks = Math.max(0, elixirRemainingTicks - 1); }

    public boolean isStunnedOrFrozen() { return stunTicks > 0 || freezeTicks > 0; }
    public void applyStun(int ticks) {
        stunTicks = Math.max(stunTicks, ticks);
        resetBeam(); // 眩晕打断远古熔岩塔递增激光
    }

    public void applyFreeze(int ticks) {
        freezeTicks = Math.max(freezeTicks, ticks);
        resetBeam();
    }

    public void applyRage(int ticks, double boost) {
        rageTicks = Math.max(rageTicks, ticks);
        rageBoost = Math.max(rageBoost, boost);
    }

    public double currentAttackSpeedMultiplier() {
        return rageTicks > 0 ? (1.0 + rageBoost) : 1.0;
    }

    public UUID beamTargetId() { return beamTargetId; }
    public int beamDurationTicks() { return beamDurationTicks; }
    public void advanceBeam(UUID targetId, int deltaTicks) {
        if (beamTargetId == null || !beamTargetId.equals(targetId)) {
            beamTargetId = targetId;
            beamDurationTicks = 0;
        } else {
            beamDurationTicks += deltaTicks;
        }
    }

    public void resetBeam() {
        beamTargetId = null;
        beamDurationTicks = 0;
    }

    public boolean damage(double amount) {
        if (!alive || amount <= 0) return false;
        hp = Math.max(0.0, hp - amount);
        if (hp <= 0.0) {
            alive = false;
            return true;
        }
        updateDisplay();
        return false;
    }

    /** 每 tick 自然生命周期衰减，返回 true 表示寿命耗尽需要销毁。 */
    public boolean tickDecay() {
        if (!alive) return true;
        if (attackCooldownTicks > 0) attackCooldownTicks--;
        if (spawnerCooldownTicks > 0) spawnerCooldownTicks--;
        if (elixirCooldownTicks > 0) elixirCooldownTicks--;
        if (stunTicks > 0) stunTicks--;
        if (freezeTicks > 0) freezeTicks--;
        if (rageTicks > 0) {
            rageTicks--;
            if (rageTicks == 0) rageBoost = 0.0;
        }
        // LIFETIME_DECAY
        double decay = maxHp / maxLifetimeTicks;
        hp = Math.max(0.0, hp - decay);
        lifetimeTicks--;
        if (lifetimeTicks % 10 == 0) updateDisplay();
        if (hp <= 0.0 || lifetimeTicks <= 0) {
            alive = false;
            return true;
        }
        return false;
    }

    public void updateDisplay() {
        if (hpDisplay == null || !hpDisplay.isValid()) return;
        double ratio = maxHp > 0 ? Math.clamp(hp / maxHp, 0.0, 1.0) : 0.0;
        int filled = (int) Math.round(ratio * 6);
        String bar = team.miniMessageTag() + "█".repeat(filled) + "<dark_gray>" + "█".repeat(6 - filled) + "</dark_gray>";
        String extra = "";
        TraitSpec gen = spec.findTrait("ELIXIR_GENERATOR");
        if (gen != null) {
            extra = String.format(Locale.ROOT, "\n<light_purple>%s</light_purple> <aqua>%.1fs</aqua>",
                    ownerName, Math.max(0, elixirCooldownTicks / 20.0));
        }
        String text = String.format(Locale.ROOT, "%s%s <gray>%.0fs</gray>\n%s <white>%.0f</white>%s",
                team.miniMessageTag(), cardName, Math.max(0, lifetimeTicks / 20.0), bar, Math.max(0, hp), extra);
        hpDisplay.text(MM.deserialize(text));
    }

    public void remove() {
        alive = false;
        for (BlockDisplay bd : displays) {
            if (bd.isValid()) bd.remove();
        }
        displays.clear();
        if (coreEntity != null && coreEntity.isValid()) coreEntity.remove();
        coreEntity = null;
        if (interactBox != null && interactBox.isValid()) interactBox.remove();
        interactBox = null;
        if (hpDisplay != null && hpDisplay.isValid()) hpDisplay.remove();
        hpDisplay = null;
    }
}
