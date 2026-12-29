package com.mlc.mlcgames.clash.player;

import com.mlc.mlcgames.clash.state.TeamSide;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.UUID;

/** 对局中每位指挥官的运行时上下文。 */
public final class ClashPlayer {
    private final UUID uuid;
    private final String name;
    private final PlayerSnapshot snapshot;
    private TeamSide team;
    private ElixirManager elixir;
    private DeckCycle cycle;
    private double towerDamageDealt;
    private int cardsPlayed;
    private int lastSyncedWholeElixir = -1;
    private Location lastAimGround;
    private String lastAimCardId;
    private boolean lastAimValid;

    public ClashPlayer(Player player) {
        this.uuid = player.getUniqueId();
        this.name = player.getName();
        this.snapshot = PlayerSnapshot.capture(player);
    }

    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public PlayerSnapshot snapshot() { return snapshot; }
    public Player bukkit() { return Bukkit.getPlayer(uuid); }

    public TeamSide team() { return team; }
    public void setTeam(TeamSide team) { this.team = team; }

    public ElixirManager elixir() { return elixir; }
    public void initMatchState(int maxElixir, double initialElixir, java.util.List<String> deckIds) {
        this.elixir = new ElixirManager(maxElixir, initialElixir);
        this.cycle = new DeckCycle(deckIds);
        this.towerDamageDealt = 0.0;
        this.cardsPlayed = 0;
        this.lastSyncedWholeElixir = -1;
        this.lastAimGround = null;
        this.lastAimCardId = null;
        this.lastAimValid = false;
    }

    public DeckCycle cycle() { return cycle; }
    public double towerDamageDealt() { return towerDamageDealt; }
    public void addTowerDamage(double dmg) { this.towerDamageDealt += dmg; }
    public int cardsPlayed() { return cardsPlayed; }
    public void incCardsPlayed() { this.cardsPlayed++; }

    public int lastSyncedWholeElixir() { return lastSyncedWholeElixir; }
    public void setLastSyncedWholeElixir(int v) { this.lastSyncedWholeElixir = v; }

    public Location lastAimGround() { return lastAimGround; }
    public String lastAimCardId() { return lastAimCardId; }
    public boolean lastAimValid() { return lastAimValid; }
    public void updateAim(Location ground, String cardId, boolean valid) {
        this.lastAimGround = ground;
        this.lastAimCardId = cardId;
        this.lastAimValid = valid;
    }
}
