package com.supermartijn642.scarecrowsterritory;

import com.supermartijn642.configlib.api.ConfigBuilders;
import com.supermartijn642.configlib.api.IConfigBuilder;
import net.minecraft.world.entity.MobCategory;

import java.util.function.Supplier;

/**
 * Created 11/30/2020 by SuperMartijn642
 */
public class ScarecrowsTerritoryConfig {

    public static final Supplier<Boolean> loadSpawners;
    public static final Supplier<Boolean> passiveMobSpawning;
    public static final Supplier<Double> passiveMobRange;
    public static final Supplier<Integer> monsterCap;
    public static final Supplier<Integer> creatureCap;
    public static final Supplier<Integer> ambientCap;
    public static final Supplier<Integer> waterCreatureCap;
    public static final Supplier<Integer> waterAmbientCap;
    public static final Supplier<Integer> undergroundWaterCreatureCap;
    public static final Supplier<Integer> axolotlCap;

    static{
        IConfigBuilder builder = ConfigBuilders.newTomlConfig("scarecrowsterritory", null, false);

        builder.push("General");

        loadSpawners = builder.comment("Should the scarecrows keep spawners in range activated?").define("loadSpawners", true);
        passiveMobSpawning = builder.comment("Should mobs passively spawn within the scarecrows' range").define("passiveMobSpawning", true);
        passiveMobRange = builder.comment("In what range will mobs passively spawn?").define("passiveMobRange", 8, 1, 128d);
        monsterCap = builder.comment("How many monsters can be near a scarecrow before it stops spawning them? Counts monsters within 128 blocks of the scarecrow, like a player's mob cap.").define("monsterCap", 70, 0, 1000);
        creatureCap = builder.comment("How many animals can be near a scarecrow before it stops spawning them? Counts animals within 128 blocks of the scarecrow, like a player's mob cap.").define("creatureCap", 10, 0, 1000);
        ambientCap = builder.comment("How many ambient mobs like bats can be near a scarecrow before it stops spawning them? Counts ambient mobs like bats within 128 blocks of the scarecrow, like a player's mob cap.").define("ambientCap", 15, 0, 1000);
        waterCreatureCap = builder.comment("How many water creatures can be near a scarecrow before it stops spawning them? Counts water creatures within 128 blocks of the scarecrow, like a player's mob cap.").define("waterCreatureCap", 5, 0, 1000);
        waterAmbientCap = builder.comment("How many fish can be near a scarecrow before it stops spawning them? Counts fish within 128 blocks of the scarecrow, like a player's mob cap.").define("waterAmbientCap", 20, 0, 1000);
        undergroundWaterCreatureCap = builder.comment("How many glow squids can be near a scarecrow before it stops spawning them? Counts glow squids within 128 blocks of the scarecrow, like a player's mob cap.").define("undergroundWaterCreatureCap", 5, 0, 1000);
        axolotlCap = builder.comment("How many axolotls can be near a scarecrow before it stops spawning them? Counts axolotls within 128 blocks of the scarecrow, like a player's mob cap.").define("axolotlCap", 5, 0, 1000);

        builder.pop();

        builder.build();
    }

    public static int getMobCap(MobCategory category){
        return switch(category){
            case MONSTER -> monsterCap.get();
            case CREATURE -> creatureCap.get();
            case AMBIENT -> ambientCap.get();
            case WATER_CREATURE -> waterCreatureCap.get();
            case WATER_AMBIENT -> waterAmbientCap.get();
            case UNDERGROUND_WATER_CREATURE -> undergroundWaterCreatureCap.get();
            case AXOLOTLS -> axolotlCap.get();
            default -> category.getMaxInstancesPerChunk();
        };
    }

    public static void init(){
        // Force this class to be loaded
    }
}
