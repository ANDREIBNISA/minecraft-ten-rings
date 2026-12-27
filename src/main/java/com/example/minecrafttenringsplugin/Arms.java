package com.example.minecrafttenringsplugin;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Everything about one player's rings right now. Times are server ticks. */
final class Arms {

    /** What the held right click is for. */
    enum Use { THROW, DEFEND, NOTHING }

    /** The rings swinging in front of the player. */
    static final class Swing {
        final List<ItemDisplay> rings = new ArrayList<>();
        /** Other ring users in reach: hurt a moment later, unless they swing back in time. */
        final List<Player> rivals = new ArrayList<>();
        double damage;
        boolean flip;
        int ticks;
    }

    Player player;
    final Worn worn;
    final List<Flight.Volley> volleys = new ArrayList<>();
    /** Bouncing, lying around or on their way back. */
    final List<Flight.Ring> loose = new ArrayList<>();
    final Dash.State dash = new Dash.State();

    Swing swing;
    Moves.Move move;
    boolean flip;
    int nextSwing;
    int lastSwing = -1000;

    Use use;
    /** How long a throw has been held, or 0. */
    int held;

    int burstReady;
    int defendReady;
    int barrageReady;
    BossBar bar;

    Arms(Player player) {
        this.player = player;
        worn = Worn.of(player);
    }

    boolean isBusy() {
        return swing != null || move != null;
    }

    boolean anyOut() {
        return !volleys.isEmpty() || !loose.isEmpty();
    }

    /** How many rings of an arm (0: the other one, 1: the main one) are away. */
    int out(int arm) {
        int out = 0;
        for (Flight.Volley volley : volleys) {
            for (Flight.Ring ring : volley.rings) {
                out += ring.arm == arm ? 1 : 0;
            }
        }
        for (Flight.Ring ring : loose) {
            out += ring.arm == arm ? 1 : 0;
        }
        return out;
    }

    /** How many rings of an arm aren't away. They may be swinging. */
    int here(int arm) {
        return arm == 0 && !worn.ten ? 0 : Math.max(0, 5 - out(arm));
    }

    /** How many rings the arm itself shows. */
    int shown(int arm) {
        return isBusy() ? 0 : here(arm);
    }
}
