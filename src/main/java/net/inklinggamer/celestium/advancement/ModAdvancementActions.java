package net.inklinggamer.celestium.advancement;

import net.inklinggamer.celestium.Celestium;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class ModAdvancementActions {
    public static final Identifier PLAYER_JOINED = action("player_joined");
    public static final Identifier A_STRANGE_ENERGY = action("a_strange_energy");
    public static final Identifier FULLY_ASCENDED = action("fully_ascended");
    public static final Identifier TOUCH_GRASS = action("touch_grass");
    public static final Identifier BOUND_TO_THE_SKY = action("bound_to_the_sky");
    public static final Identifier X_MARKS_THE_CHAMBER = action("x_marks_the_chamber");
    public static final Identifier SOUNDING_THE_DEPTHS = action("sounding_the_depths");
    public static final Identifier SEEING_RED = action("seeing_red");
    public static final Identifier MOTHERLODE = action("motherlode");
    public static final Identifier WHO_NEEDS_LADDERS = action("who_needs_ladders");
    public static final Identifier FREQUENT_FLYER = action("frequent_flyer");

    private ModAdvancementActions() {
    }

    public static void triggerPlayerJoined(ServerPlayer player) {
        trigger(player, PLAYER_JOINED);
    }

    public static void triggerAStrangeEnergy(ServerPlayer player) {
        trigger(player, A_STRANGE_ENERGY);
    }

    public static void triggerFullyAscended(ServerPlayer player) {
        trigger(player, FULLY_ASCENDED);
    }

    public static void triggerTouchGrass(ServerPlayer player) {
        trigger(player, TOUCH_GRASS);
    }

    public static void triggerBoundToTheSky(ServerPlayer player) {
        trigger(player, BOUND_TO_THE_SKY);
    }

    public static void triggerXMarksTheChamber(ServerPlayer player) {
        trigger(player, X_MARKS_THE_CHAMBER);
    }

    public static void triggerSoundingTheDepths(ServerPlayer player) {
        trigger(player, SOUNDING_THE_DEPTHS);
    }

    public static void triggerSeeingRed(ServerPlayer player) {
        trigger(player, SEEING_RED);
    }

    public static void triggerMotherlode(ServerPlayer player) {
        trigger(player, MOTHERLODE);
    }

    public static void triggerWhoNeedsLadders(ServerPlayer player) {
        trigger(player, WHO_NEEDS_LADDERS);
    }

    public static void triggerFrequentFlyer(ServerPlayer player) {
        trigger(player, FREQUENT_FLYER);
    }

    private static void trigger(ServerPlayer player, Identifier action) {
        ModAdvancementCriteria.triggerAction(player, action);
    }

    private static Identifier action(String path) {
        return Identifier.fromNamespaceAndPath(Celestium.MOD_ID, path);
    }
}
