package com.tempestwings;

import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;

/** Every wing set: shape, particles, and textures (textures/wings/&lt;id&gt;.png and &lt;id&gt;_circle.png). */
public enum WingStyle {
    VOID("void", "Void", 0xB45CFF, Family.FEATHERS, 0.62f,
            ParticleTypes.PORTAL, 0.35f, ParticleTypes.REVERSE_PORTAL, 0.10f),
    STORM("storm", "Storm", 0x8FB0FF, Family.FEATHERS, 0.50f,
            ParticleTypes.ELECTRIC_SPARK, 0.30f, null, 0f),
    NATURE("nature", "Nature", 0x5CF0A8, Family.FEATHERS, 0.55f,
            ParticleTypes.HAPPY_VILLAGER, 0.12f, null, 0f),
    FROST("frost", "Frost", 0xB4E6FF, Family.FEATHERS, 0.55f,
            ParticleTypes.SNOWFLAKE, 0.35f, null, 0f),
    FLAME("flame", "Flame", 0xFF9A1E, Family.FEATHERS, 0.60f,
            ParticleTypes.FLAME, 0.40f, ParticleTypes.LARGE_SMOKE, 0.04f),
    DEVIL("devil", "Devil", 0xFF3A1E, Family.MEMBRANE, 0.50f,
            ParticleTypes.FLAME, 0.16f, ParticleTypes.CRIMSON_SPORE, 0.30f),
    DRAGON("dragon", "Dragon", 0x4EE07A, Family.MEMBRANE, 0f,
            ParticleTypes.WARPED_SPORE, 0.30f, ParticleTypes.LARGE_SMOKE, 0.06f),
    ENDER("ender", "Ender Dragon", 0xD04CFF, Family.MEMBRANE, 0.50f,
            ParticleTypes.PORTAL, 0.45f, ParticleTypes.REVERSE_PORTAL, 0.15f),
    WITHER("wither", "Wither", 0x7AD8FF, Family.MEMBRANE, 0f,
            ParticleTypes.SOUL_FIRE_FLAME, 0.25f, ParticleTypes.SOUL, 0.08f),
    ANGEL("angel", "Angel", 0xFFE08A, Family.FEATHERS, 0.65f,
            ParticleTypes.END_ROD, 0.20f, null, 0f),
    PHOENIX("phoenix", "Phoenix", 0xFF6A1E, Family.FEATHERS, 0.60f,
            ParticleTypes.FLAME, 0.35f, null, 0f),
    CRYSTAL("crystal", "Crystal", 0x7AE6F5, Family.FEATHERS, 0.55f,
            ParticleTypes.END_ROD, 0.25f, ParticleTypes.ENCHANT, 0.12f),
    GALAXY("galaxy", "Galaxy", 0x7A6CFF, Family.FEATHERS, 0.60f,
            ParticleTypes.ENCHANT, 0.25f, ParticleTypes.END_ROD, 0.10f),
    FAIRY("fairy", "Fairy", 0xFF9AE6, Family.INSECT, 0.55f,
            ParticleTypes.CHERRY_LEAVES, 0.15f, ParticleTypes.END_ROD, 0.12f),
    /** One slot for the player's own wing pictures (see {@link CustomWings}); a copy of Fairy until one is chosen. */
    CUSTOM("custom", "Custom", 0xE6E6E6, Family.INSECT, 0.55f,
            ParticleTypes.END_ROD, 0.10f, null, 0f);

    /** Only used for the label in the settings screen. */
    public enum Family {
        FEATHERS("Feathered wings"), MEMBRANE("Bone and skin wings"), INSECT("Insect wings");

        public final String label;

        Family(String label) {
            this.label = label;
        }
    }

    /** The glow / burst sprite behind the back during the reveal (tinted with the accent colour). */
    public static final Identifier AURA_TEXTURE = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/aura.png");

    public final String id;
    public final String displayName;
    /** 0xRRGGBB colour used for highlights in the settings screen. */
    public final int accent;
    public final Family family;
    /** The wing rig (feathers, or bones + skin, or a flat strip). */
    public final WingModel model;
    /** Size of the smaller lower pair relative to the main pair; 0 = this style has no second pair. */
    public final float lowerScale;
    public final ParticleEffect particle;
    /** Chance per wing per tick of spawning one particle (scaled by how open the wing is). */
    public final float particleChance;
    public final ParticleEffect particle2;
    public final float particleChance2;
    /** Feather / skin / strip texture (textures/wings/&lt;id&gt;.png). */
    public final Identifier wingTexture;
    /** Bone texture of membrane wings (textures/wings/&lt;id&gt;_arm.png). */
    public final Identifier armTexture;
    /** Rendered thumbnail for the settings screen (textures/wings/&lt;id&gt;_icon.png). */
    public final Identifier iconTexture;
    public final Identifier ringTexture;

    WingStyle(String id, String displayName, int accent, Family family, float lowerScale,
              ParticleEffect particle, float particleChance, ParticleEffect particle2, float particleChance2) {
        this.id = id;
        this.displayName = displayName;
        this.accent = accent;
        this.family = family;
        this.model = WingModels.get(id);
        this.lowerScale = lowerScale;
        this.particle = particle;
        this.particleChance = particleChance;
        this.particle2 = particle2;
        this.particleChance2 = particleChance2;
        this.wingTexture = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/" + id + ".png");
        // the custom slot has no ring or bone art of its own: it borrows Fairy's
        String borrowed = id.equals("custom") ? "fairy" : id;
        this.armTexture = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/" + borrowed + "_arm.png");
        this.iconTexture = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/" + id + "_icon.png");
        this.ringTexture = Identifier.of(TempestWingsClient.MOD_ID, "textures/wings/" + borrowed + "_circle.png");
    }

    public WingStyle next() {
        WingStyle[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static WingStyle byId(String id) {
        for (WingStyle style : values()) {
            if (style.id.equalsIgnoreCase(id)) {
                return style;
            }
        }
        return VOID;
    }
}
