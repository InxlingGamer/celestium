package net.inklinggamer.celestium.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.inklinggamer.celestium.Celestium;
import net.inklinggamer.celestium.advancement.CelestiumAdvancementHelper;
import net.inklinggamer.celestium.client.xray.CelestiumXrayIrisCompat;
import net.inklinggamer.celestium.item.CelestiumGear;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Makes the bright crystals of the armor shine on everyone who wears the full set. It is never drawn in first person.
 * The textures are the bright parts of the armor textures, already nearly transparent: MakeUp ignores the color given here.
 */
public final class CelestiumSetGlowLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final int FULL_BRIGHT = 15728880;
    private static final float PULSE_TICKS = 60.0F;
    /** After the armor and its enchantment glint. */
    private static final int ORDER = 10;
    /** Most shader packs make glowing textures so bright that they spill light. Complementary does that only for its own list of mobs. */
    private static final float[] COMPLEMENTARY_LIGHT = {0.64F, 0.76F, 1.0F};
    private static final RenderType GLOW = RenderTypes.eyes(texture("glow"));
    private static final RenderType STRONG_GLOW = RenderTypes.eyes(texture("strong"));
    private static final RenderType LIGHT = RenderTypes.energySwirl(texture("light"), 0.0F, 0.0F);

    private final PlayerModel armor = createModel();

    private CelestiumSetGlowLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer);
    }

    public static void register() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatarRenderer) {
                helper.register(new CelestiumSetGlowLayer(avatarRenderer));
            }
        });
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, AvatarRenderState state, float yRot, float xRot) {
        if (!CelestiumClientOptions.isArmorGlowEnabled()
                || state.isInvisible
                || CelestiumXrayIrisCompat.isShadowPass()
                || !CelestiumAdvancementHelper.isFullyAscended(state.headEquipment, state.chestEquipment, state.legsEquipment, state.feetEquipment)
                || CelestiumGear.isDormant(state.headEquipment) && CelestiumGear.isDormant(state.chestEquipment)
                && CelestiumGear.isDormant(state.legsEquipment) && CelestiumGear.isDormant(state.feetEquipment)) {
            return;
        }

        float pulse = 0.75F + 0.25F * (float) Math.sin(state.ageInTicks * Math.TAU / PULSE_TICKS);
        if (!CelestiumShaderPack.isComplementary()) {
            submit(poseStack, collector, state, GLOW, ARGB.white(pulse), ORDER);
            return;
        }

        submit(poseStack, collector, state, STRONG_GLOW, ARGB.white(pulse), ORDER);
        // Added light makes the picture brighter than white, which Complementary turns into a glow around the armor.
        int light = ARGB.colorFromFloat(1.0F, COMPLEMENTARY_LIGHT[0] * pulse, COMPLEMENTARY_LIGHT[1] * pulse, COMPLEMENTARY_LIGHT[2] * pulse);
        submit(poseStack, collector, state, LIGHT, light, ORDER + 1);
    }

    private void submit(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state, RenderType type, int color, int order) {
        collector.order(order).submitModel(armor, state, poseStack, type, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, 0, null);
    }

    /**
     * All four armor pieces in one model with one texture, the leggings in its lower half. Minecraft draws glowing models
     * together only when they follow each other with the same texture, so separate pieces would cost several draws per player.
     */
    private static PlayerModel createModel() {
        // Slightly larger than the armor (0.5 and 1), which Minecraft draws a little closer to the camera.
        CubeDeformation inner = new CubeDeformation(0.62F);
        CubeDeformation outer = new CubeDeformation(1.12F);
        MeshDefinition mesh = HumanoidModel.createMesh(outer, 0.0F);
        PartDefinition root = mesh.getRoot();
        root.getChild("head").addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.getChild("body");
        body.addOrReplaceChild("leggings", CubeListBuilder.create().texOffs(16, 48).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, inner), PartPose.ZERO);
        body.addOrReplaceChild("jacket", CubeListBuilder.create(), PartPose.ZERO);
        for (String side : new String[] {"left", "right"}) {
            boolean left = side.equals("left");
            root.getChild(side + "_arm").addOrReplaceChild(side + "_sleeve", CubeListBuilder.create(), PartPose.ZERO);
            PartDefinition leg = root.addOrReplaceChild(side + "_leg", leg(16, left, outer), PartPose.offset(left ? 1.9F : -1.9F, 12.0F, 0.0F));
            leg.addOrReplaceChild("leggings", leg(48, left, inner), PartPose.ZERO);
            leg.addOrReplaceChild(side + "_pants", CubeListBuilder.create(), PartPose.ZERO);
        }
        return new PlayerModel(LayerDefinition.create(mesh, 64, 64).bakeRoot(), false) {
            @Override
            public void setupAnim(AvatarRenderState state) {
                super.setupAnim(state);
                showActivePieces(this, state);
            }
        };
    }

    /**
     * [1.3] A dormant piece (one durability point left, break protection) does not glow; the rest of the set still does.
     * Minecraft draws the model later and poses it for each player right before, with that player's state, so the parts
     * are chosen here and not in {@link #submit}: the model is shared by all players.
     */
    private static void showActivePieces(PlayerModel model, AvatarRenderState state) {
        boolean helmet = !CelestiumGear.isDormant(state.headEquipment);
        boolean chestplate = !CelestiumGear.isDormant(state.chestEquipment);
        boolean leggings = !CelestiumGear.isDormant(state.legsEquipment);
        boolean boots = !CelestiumGear.isDormant(state.feetEquipment);
        model.head.visible = helmet;
        // The body and the legs hold the leggings as children: skipDraw hides only their own cubes.
        model.body.skipDraw = !chestplate;
        model.leftArm.visible = chestplate;
        model.rightArm.visible = chestplate;
        model.body.getChild("leggings").visible = leggings;
        model.leftLeg.skipDraw = !boots;
        model.rightLeg.skipDraw = !boots;
        model.leftLeg.getChild("leggings").visible = leggings;
        model.rightLeg.getChild("leggings").visible = leggings;
    }

    private static CubeListBuilder leg(int textureY, boolean left, CubeDeformation size) {
        return CubeListBuilder.create().texOffs(0, textureY).mirror(left).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, size.extend(-0.1F));
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Celestium.MOD_ID, "textures/entity/set_glow/" + name + ".png");
    }
}
