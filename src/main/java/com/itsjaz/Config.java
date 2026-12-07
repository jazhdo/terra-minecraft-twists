package com.itsjaz;

import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    public enum Goal {
        DIAMONDS,
        GAME_END
    };
    public enum WinText {
        CHALLENGE_COMPLETED("Challenge Complete!", false),
        GAME_WON("Game Won!", false),
        SUCCESS("Success!", true),
        GOOD_JOB("Good Job!", false),
        CONGRATULATIONS("Congratulations!", true);

        private String text;
        private boolean secondary;

        WinText(String text, boolean secondary) {
            this.text = text;
            this.secondary = secondary;
        }

        public String getText() {
            return text;
        }

        public String getSecondary() {
            return secondary ? "You've completed the challenge" : null;
        }
    }
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.translation("minecrafttwists.configuration.twists").push("twists");
    }
    
    public static final ModConfigSpec.BooleanValue RANDOM_CHUNKS = BUILDER.translation("minecrafttwists.configuration.twists.random_chunks").define("random_chunks", false);
    public static final ModConfigSpec.BooleanValue SINGLE_CRAFTING_RECIPES = BUILDER.translation("minecrafttwists.configuration.twists.single_crafting_recipes").define("single_crafting_recipes", false);
    public static final ModConfigSpec.BooleanValue FLOOR_IS_HELD_BLOCK = BUILDER.translation("minecrafttwists.configuration.twists.floor_is_held_block").define("floor_is_held_block", false);

    static {
        BUILDER.translation("minecrafttwists.configuration.twists.walking_enchants_items").push("walking_enchants_items");
    }

    public static final ModConfigSpec.BooleanValue WALKING_ENCHANTS_ITEMS = BUILDER.translation("minecrafttwists.configuration.twists.walking_enchants_items.active").define("active", false);
    public static final ModConfigSpec.IntValue WALKING_ENCHANTS_ITEMS_FREQUENCY = BUILDER.translation("minecrafttwists.configuration.twists.walking_enchants_items.frequency").defineInRange("frequency", 20, 1, 20);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec.BooleanValue PLACED_BLOCK_REPLACES_CHUNK = BUILDER.translation("minecrafttwists.configuration.twists.placed_block_replaces_chunk").define("placed_block_replaces_chunk", false);

    static {
        BUILDER.translation("minecrafttwists.configuration.twists.step_on_a_letter").push("step_on_a_letter");
    }

    public static final ModConfigSpec.BooleanValue STEP_ON_A_LETTER = BUILDER.translation("minecrafttwists.configuration.twists.step_on_a_letter.active").define("active", false);
    public static final ModConfigSpec.IntValue STEP_ON_A_LETTER_WAIT = BUILDER.translation("minecrafttwists.configuration.twists.step_on_a_letter.wait").defineInRange("wait", 120, 1, 100000000);
    public static final ModConfigSpec.IntValue STEP_ON_A_LETTER_COUNTDOWN = BUILDER.translation("minecrafttwists.configuration.twists.step_on_a_letter.countdown").defineInRange("countdown", 10, 1, 30);
    public static final ModConfigSpec.IntValue STEP_ON_A_LETTER_REMOVE_LENGTH = BUILDER.translation("minecrafttwists.configuration.twists.step_on_a_letter.remove_length").defineInRange("remove_length", 20, 1, 60);

    static {
        BUILDER.pop();
        BUILDER.pop();
        BUILDER.translation("minecrafttwists.configuration.goal").push("goal");
    }

    public static final ModConfigSpec.ConfigValue<Goal> GOAL = BUILDER.translation("minecrafttwists.configuration.goal.goal").defineEnum("goal", Goal.DIAMONDS);
    public static final ModConfigSpec.EnumValue<WinText> WIN_TEXT = BUILDER.translation("minecrafttwists.configuration.goal.win_text").defineEnum("win_text", WinText.CHALLENGE_COMPLETED);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();
}
