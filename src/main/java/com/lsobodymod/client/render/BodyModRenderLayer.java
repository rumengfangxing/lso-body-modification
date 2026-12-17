package com.lsobodymod.client.render;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.BodyModApi;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.IBodyPartRenderSpec;
import com.lsobodymod.api.InterfaceSlot;
import com.lsobodymod.api.LimbSide;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.OrganMountState;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.client.ToolHandClientHelper;
import com.lsobodymod.compat.playeranim.PlayerAnimBridge;
import com.lsobodymod.data.MountTransformManager;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.ToolHandHandler;
import com.lsobodymod.registry.ModTags;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.core.animation.Animation;
import software.bernie.geckolib.core.animation.EasingType;
import software.bernie.geckolib.core.keyframe.AnimationPoint;
import software.bernie.geckolib.core.keyframe.BoneAnimation;
import software.bernie.geckolib.core.keyframe.Keyframe;
import software.bernie.geckolib.core.keyframe.KeyframeStack;
import software.bernie.geckolib.core.state.BoneSnapshot;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.util.RenderUtils;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Third-person (and shared helper for first-person) player render layer for prosthetics,
 * organ interfaces, and mounted organs.
 * <p>
 * Always binds to the player's <b>true anatomical bone</b> ({@code leftArm}, {@code rightArm},
 * {@code head}, {@code body}, {@code leftLeg}, {@code rightLeg}) regardless of
 * {@link HumanoidArm#LEFT} main-hand swap.
 */
public class BodyModRenderLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation WHITE_TEXTURE =
            new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final Map<ResourceLocation, Boolean> GEO_AVAILABILITY_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Optional<Method>> VALUE_GETTER_CACHE = new ConcurrentHashMap<>();
    private static volatile Method kfStartValueMethod;
    private static volatile Method kfEndValueMethod;
    private static volatile boolean reflectionResolved;

    public enum AnimState {
        // Bio track states
        STEADY_PULSE,
        RESTLESS_TWITCH,
        REJECTION_SPASM,
        // Mech track states
        GEAR_IDLE,
        OVERLOAD,
        LOW_DURABILITY_SPARK,
        // ToolHand contextual clips
        UNPOWERED_LOCK,
        MORPH_SWITCH,
        WORK_DRILL,
        WORK_SAW,
        WORK_PROCESS_MAINHAND
    }

    private final boolean lowerBodyOnly;

    public BodyModRenderLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        this(parent, false);
    }

    public BodyModRenderLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
                              boolean lowerBodyOnly) {
        super(parent);
        this.lowerBodyOnly = lowerBodyOnly;
        if (lowerBodyOnly) {
            PlayerAnimBridge.markLowerPart(this);
        }
    }

    @Override
    public void render(PoseStack poseStack,
                       MultiBufferSource bufferSource,
                       int packedLight,
                       AbstractClientPlayer player,
                       float limbSwing,
                       float limbSwingAmount,
                       float partialTick,
                       float ageInTicks,
                       float netHeadYaw,
                       float headPitch) {
        if (player.isInvisible()) {
            return;
        }

        BodyModificationProvider.get(player).ifPresent(cap -> {
            PlayerModel<AbstractClientPlayer> model = this.getParentModel();
            renderAllProsthetics(poseStack, bufferSource, packedLight, player, model, cap, ageInTicks, lowerBodyOnly);
            if (!lowerBodyOnly) {
                renderAllOrgans(poseStack, bufferSource, packedLight, player, model, cap, ageInTicks);
            }
        });
    }

    private static boolean isLowerSlot(ProstheticSlot slot) {
        return slot == ProstheticSlot.LEFT_LEG
                || slot == ProstheticSlot.RIGHT_LEG
                || slot == ProstheticSlot.LEFT_FOOT
                || slot == ProstheticSlot.RIGHT_FOOT;
    }

    private static void renderAllProsthetics(PoseStack poseStack,
                                             MultiBufferSource bufferSource,
                                             int packedLight,
                                             AbstractClientPlayer player,
                                             PlayerModel<AbstractClientPlayer> model,
                                             IBodyModificationCapability cap,
                                             float ageInTicks,
                                             boolean lowerBodyOnly) {
        boolean slim = "slim".equals(player.getModelName());
        for (ProstheticSlot slot : ProstheticSlot.values()) {
            if (isLowerSlot(slot) != lowerBodyOnly) {
                continue;
            }
            LimbState state = cap.getLimbState(slot);
            if (state.getTrackType() == LimbTrackType.NATIVE_FLESH && !state.isAmputated()) {
                continue;
            }
            if (state.isAmputated() && !cap.isShowAmputatedOverlay()) {
                continue;
            }
            if (!state.isAmputated() && cap.isSlotVanityHidden(slot)) {
                continue;
            }
            String boneName = getBoneName(slot);
            ModelPart bone = getModelPart(model, boneName);
            if (bone == null) {
                continue;
            }

            ItemStack stack = state.getProstheticStack();
            AnimState animState = evaluateLimbAnimState(player, cap, state);
            boolean hideDistal = shouldHideBuiltInDistalSubBones(cap, slot);

            poseStack.pushPose();
            bone.translateAndRotate(poseStack);
            if (hasResolvedGeoModel(stack)) {
                applyProstheticGeoTransform(poseStack, boneName, slot, stack, slim);
                tryRenderGeoModel(poseStack, bufferSource, packedLight, player.getUUID(), slot.name(), "3p", stack, cap, animState, ageInTicks, hideDistal);
            } else {
                MountTransformManager.INSTANCE.applySlotDefault(poseStack, boneName);
                applyProstheticSubOffset(poseStack, slot);
                MountTransformManager.INSTANCE.applyItemOverride(poseStack, boneName, slot.name(), stack);
                applyAnimMotion(poseStack, animState, ageInTicks);
                renderProstheticPlaceholder(poseStack, bufferSource, packedLight, slot, state, animState, ageInTicks);
            }
            poseStack.popPose();
        }
    }

    private static void renderAllOrgans(PoseStack poseStack,
                                        MultiBufferSource bufferSource,
                                        int packedLight,
                                        AbstractClientPlayer player,
                                        PlayerModel<AbstractClientPlayer> model,
                                        IBodyModificationCapability cap,
                                        float ageInTicks) {
        for (InterfaceSlot slot : InterfaceSlot.values()) {
            OrganMountState mount = cap.getOrganMount(slot);
            if (!mount.hasInterface() && !mount.hasOrgan()) {
                continue;
            }
            if (slot.parentArmSlot() != null && cap.isSlotVanityHidden(slot.parentArmSlot())) {
                continue;
            }
            String boneName = getBoneName(slot);
            ModelPart bone = getModelPart(model, boneName);
            if (bone == null) {
                continue;
            }

            ItemStack renderStack = mount.hasOrgan() ? mount.getOrganStack() : mount.getInterfaceStack();
            LimbState parentLimb = slot.parentArmSlot() != null ? cap.getLimbState(slot.parentArmSlot()) : null;
            AnimState animState = evaluateOrganAnimState(mount, parentLimb);

            poseStack.pushPose();
            bone.translateAndRotate(poseStack);
            MountTransformManager.INSTANCE.applySlotDefault(poseStack, boneName);
            applyOrganSubOffset(poseStack, slot);
            MountTransformManager.INSTANCE.applyItemOverride(poseStack, boneName, slot.name(), renderStack);

            if (!tryRenderGeoModel(poseStack, bufferSource, packedLight, player.getUUID(), slot.name(), "3p", renderStack, cap, animState, ageInTicks, false)) {
                applyAnimMotion(poseStack, animState, ageInTicks);
                renderOrganPlaceholder(poseStack, bufferSource, packedLight, slot, mount, animState, ageInTicks);
            }
            poseStack.popPose();
        }
    }

    /**
     * Renders upper-body prosthetic arms/hands and arm-mounted organs during a PlayerAnimator
     * {@code FirstPersonMode.THIRD_PERSON_MODEL} render pass (where {@code LivingEntityRendererMixin}
     * strips all non-{@code PlayerItemInHandLayer} layers).
     */
    public static void renderFirstPersonPassUpperBody(PoseStack poseStack,
                                                      MultiBufferSource bufferSource,
                                                      int packedLight,
                                                      AbstractClientPlayer player,
                                                      PlayerModel<AbstractClientPlayer> model,
                                                      float ageInTicks,
                                                      boolean showLeftArm,
                                                      boolean showRightArm) {
        if (player == null || player.isInvisible() || (!showLeftArm && !showRightArm)) {
            return;
        }
        BodyModificationProvider.get(player).ifPresent(cap -> {
            boolean slim = "slim".equals(player.getModelName());
            for (ProstheticSlot slot : new ProstheticSlot[]{
                    ProstheticSlot.LEFT_ARM, ProstheticSlot.LEFT_HAND,
                    ProstheticSlot.RIGHT_ARM, ProstheticSlot.RIGHT_HAND
            }) {
                boolean isLeft = slot.getSide() == LimbSide.LEFT;
                if ((isLeft && !showLeftArm) || (!isLeft && !showRightArm)) {
                    continue;
                }
                LimbState state = cap.getLimbState(slot);
                if (state.getTrackType() == LimbTrackType.NATIVE_FLESH && !state.isAmputated()) {
                    continue;
                }
                if (state.isAmputated() && !cap.isShowAmputatedOverlay()) {
                    continue;
                }
                if (!state.isAmputated() && cap.isSlotVanityHidden(slot)) {
                    continue;
                }
                String boneName = getBoneName(slot);
                ModelPart bone = getModelPart(model, boneName);
                if (bone == null) {
                    continue;
                }
                ItemStack stack = state.getProstheticStack();
                AnimState animState = evaluateLimbAnimState(player, cap, state);
                boolean hideDistal = shouldHideBuiltInDistalSubBones(cap, slot);

                poseStack.pushPose();
                bone.translateAndRotate(poseStack);
                if (hasResolvedGeoModel(stack)) {
                    applyProstheticGeoTransform(poseStack, boneName, slot, stack, slim);
                    tryRenderGeoModel(poseStack, bufferSource, packedLight, player.getUUID(), slot.name(), "1p_model", stack, cap, animState, ageInTicks, hideDistal);
                } else {
                    MountTransformManager.INSTANCE.applySlotDefault(poseStack, boneName);
                    applyProstheticSubOffset(poseStack, slot);
                    MountTransformManager.INSTANCE.applyItemOverride(poseStack, boneName, slot.name(), stack);
                    applyAnimMotion(poseStack, animState, ageInTicks);
                    renderProstheticPlaceholder(poseStack, bufferSource, packedLight, slot, state, animState, ageInTicks);
                }
                poseStack.popPose();
            }

            for (InterfaceSlot slot : new InterfaceSlot[]{
                    InterfaceSlot.LEFT_SHOULDER, InterfaceSlot.LEFT_FOREARM,
                    InterfaceSlot.RIGHT_SHOULDER, InterfaceSlot.RIGHT_FOREARM
            }) {
                boolean isLeft = slot == InterfaceSlot.LEFT_SHOULDER || slot == InterfaceSlot.LEFT_FOREARM;
                if ((isLeft && !showLeftArm) || (!isLeft && !showRightArm)) {
                    continue;
                }
                OrganMountState mount = cap.getOrganMount(slot);
                if (!mount.hasInterface() && !mount.hasOrgan()) {
                    continue;
                }
                if (slot.parentArmSlot() != null && cap.isSlotVanityHidden(slot.parentArmSlot())) {
                    continue;
                }
                String boneName = getBoneName(slot);
                ModelPart bone = getModelPart(model, boneName);
                if (bone == null) {
                    continue;
                }
                ItemStack renderStack = mount.hasOrgan() ? mount.getOrganStack() : mount.getInterfaceStack();
                LimbState parentLimb = slot.parentArmSlot() != null ? cap.getLimbState(slot.parentArmSlot()) : null;
                AnimState animState = evaluateOrganAnimState(mount, parentLimb);

                poseStack.pushPose();
                bone.translateAndRotate(poseStack);
                MountTransformManager.INSTANCE.applySlotDefault(poseStack, boneName);
                applyOrganSubOffset(poseStack, slot);
                MountTransformManager.INSTANCE.applyItemOverride(poseStack, boneName, slot.name(), renderStack);

                if (!tryRenderGeoModel(poseStack, bufferSource, packedLight, player.getUUID(), slot.name(), "1p_model", renderStack, cap, animState, ageInTicks, false)) {
                    applyAnimMotion(poseStack, animState, ageInTicks);
                    renderOrganPlaceholder(poseStack, bufferSource, packedLight, slot, mount, animState, ageInTicks);
                }
                poseStack.popPose();
            }
        });
    }

    /**
     * Renders first-person arm/hand prosthetic and forearm organ overlays
     * on the true anatomical {@link HumanoidArm}, matching {@code PlayerRenderer.renderHand}
     * resting shoulder pivot coordinates.
     */
    public static void renderFirstPersonArm(PoseStack poseStack,
                                            MultiBufferSource bufferSource,
                                            int packedLight,
                                            AbstractClientPlayer player,
                                            HumanoidArm arm) {
        BodyModificationProvider.get(player).ifPresent(cap -> {
            float ageInTicks = player.tickCount + Minecraft.getInstance().getFrameTime();
            boolean slim = "slim".equals(player.getModelName());
            float shoulderPivotX = (arm == HumanoidArm.LEFT ? 5.0f : -5.0f) / 16.0f;
            float shoulderPivotY = (slim ? 2.5f : 2.0f) / 16.0f;

            ProstheticSlot armSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            ProstheticSlot handSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_HAND : ProstheticSlot.RIGHT_HAND;
            String boneName = arm == HumanoidArm.LEFT ? "leftArm" : "rightArm";

            for (ProstheticSlot slot : new ProstheticSlot[]{armSlot, handSlot}) {
                LimbState state = cap.getLimbState(slot);
                if (state.getTrackType() == LimbTrackType.NATIVE_FLESH && !state.isAmputated()) {
                    continue;
                }
                if (state.isAmputated() && !cap.isShowAmputatedOverlay()) {
                    continue;
                }
                if (!state.isAmputated() && cap.isSlotVanityHidden(slot)) {
                    continue;
                }
                ItemStack stack = state.getProstheticStack();
                AnimState animState = evaluateLimbAnimState(player, cap, state);
                boolean hideDistal = shouldHideBuiltInDistalSubBones(cap, slot);

                poseStack.pushPose();
                poseStack.translate(shoulderPivotX, shoulderPivotY, 0.0f);
                if (hasResolvedGeoModel(stack)) {
                    applyProstheticGeoTransform(poseStack, boneName, slot, stack, slim);
                    tryRenderGeoModel(poseStack, bufferSource, packedLight, player.getUUID(), slot.name(), "1p_arm", stack, cap, animState, ageInTicks, hideDistal);
                } else {
                    MountTransformManager.INSTANCE.applySlotDefault(poseStack, boneName);
                    applyProstheticSubOffset(poseStack, slot);
                    MountTransformManager.INSTANCE.applyItemOverride(poseStack, boneName, slot.name(), stack);
                    applyAnimMotion(poseStack, animState, ageInTicks);
                    renderProstheticPlaceholder(poseStack, bufferSource, packedLight, slot, state, animState, ageInTicks);
                }
                poseStack.popPose();
            }

            InterfaceSlot forearmSlot = arm == HumanoidArm.LEFT
                    ? InterfaceSlot.LEFT_FOREARM
                    : InterfaceSlot.RIGHT_FOREARM;
            OrganMountState mount = cap.getOrganMount(forearmSlot);
            if ((mount.hasInterface() || mount.hasOrgan()) && !cap.isSlotVanityHidden(armSlot)) {
                ItemStack renderStack = mount.hasOrgan() ? mount.getOrganStack() : mount.getInterfaceStack();
                AnimState animState = evaluateOrganAnimState(mount, cap.getLimbState(armSlot));

                poseStack.pushPose();
                poseStack.translate(shoulderPivotX, shoulderPivotY, 0.0f);
                MountTransformManager.INSTANCE.applySlotDefault(poseStack, boneName);
                applyOrganSubOffset(poseStack, forearmSlot);
                MountTransformManager.INSTANCE.applyItemOverride(poseStack, boneName, forearmSlot.name(), renderStack);

                if (!tryRenderGeoModel(poseStack, bufferSource, packedLight, player.getUUID(), forearmSlot.name(), "1p_arm", renderStack, cap, animState, ageInTicks, false)) {
                    applyAnimMotion(poseStack, animState, ageInTicks);
                    renderOrganPlaceholder(poseStack, bufferSource, packedLight, forearmSlot, mount, animState, ageInTicks);
                }
                poseStack.popPose();
            }
        });
    }

    public static boolean hasResolvedGeoModel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        IBodyPartRenderSpec apiSpec = BodyModApi.getRenderSpec(stack);
        if (apiSpec != null && apiSpec.geoModel() != null) {
            return GeckoLibCache.getBakedModels().get(apiSpec.geoModel()) != null;
        }
        ResourceLocation modelId = MountTransformManager.INSTANCE.resolveModelId(stack);
        if (modelId == null) {
            return false;
        }
        ResourceLocation geoLoc = new ResourceLocation(modelId.getNamespace(), "geo/" + modelId.getPath() + ".geo.json");
        return GeckoLibCache.getBakedModels().get(geoLoc) != null;
    }

    private static void applyProstheticGeoTransform(PoseStack poseStack,
                                                    String boneName,
                                                    ProstheticSlot slot,
                                                    ItemStack stack,
                                                    boolean slim) {
        if (slim && (slot.isArm() || slot.isHand())) {
            poseStack.translate(slot.getSide() == LimbSide.LEFT ? -0.03125f : 0.03125f, 0.0f, 0.0f);
        }
        boolean mirrorSide = (slot.getSide() == LimbSide.LEFT)
                ^ MountTransformManager.INSTANCE.isItemMirroredOnly(boneName, slot.name(), stack);
        if (mirrorSide) {
            poseStack.scale(-1.0f, 1.0f, 1.0f);
        }
        MountTransformManager.INSTANCE.applyItemOverrideWithoutMirror(poseStack, boneName, slot.name(), stack);
    }

    private static boolean shouldHideBuiltInDistalSubBones(IBodyModificationCapability cap, ProstheticSlot slot) {
        if (cap == null || slot == null) {
            return false;
        }
        if (slot.isArm()) {
            ProstheticSlot childHand = slot == ProstheticSlot.LEFT_ARM
                    ? ProstheticSlot.LEFT_HAND
                    : ProstheticSlot.RIGHT_HAND;
            LimbState handState = cap.getLimbState(childHand);
            return handState.isAmputated() || handState.getTrackType() != LimbTrackType.NATIVE_FLESH;
        }
        if (slot.isLeg()) {
            ProstheticSlot childFoot = slot == ProstheticSlot.LEFT_LEG
                    ? ProstheticSlot.LEFT_FOOT
                    : ProstheticSlot.RIGHT_FOOT;
            LimbState footState = cap.getLimbState(childFoot);
            return footState.isAmputated() || footState.getTrackType() != LimbTrackType.NATIVE_FLESH;
        }
        return false;
    }

    private static boolean hasVisibleFirstPersonSlot(IBodyModificationCapability cap, ProstheticSlot slot) {
        LimbState state = cap.getLimbState(slot);
        if (state.isAmputated()) {
            return cap.isShowAmputatedOverlay();
        }
        return state.getTrackType() != LimbTrackType.NATIVE_FLESH && !cap.isSlotVanityHidden(slot);
    }

    public static boolean hasFirstPersonProstheticOrAmputation(AbstractClientPlayer player, HumanoidArm arm) {
        return BodyModificationProvider.get(player).map(cap -> {
            ProstheticSlot armSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            ProstheticSlot handSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_HAND : ProstheticSlot.RIGHT_HAND;
            return hasVisibleFirstPersonSlot(cap, armSlot) || hasVisibleFirstPersonSlot(cap, handSlot);
        }).orElse(false);
    }

    public static boolean hasFirstPersonOverlay(AbstractClientPlayer player, HumanoidArm arm) {
        return BodyModificationProvider.get(player).map(cap -> {
            ProstheticSlot armSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_ARM : ProstheticSlot.RIGHT_ARM;
            ProstheticSlot handSlot = arm == HumanoidArm.LEFT ? ProstheticSlot.LEFT_HAND : ProstheticSlot.RIGHT_HAND;
            if (hasVisibleFirstPersonSlot(cap, armSlot) || hasVisibleFirstPersonSlot(cap, handSlot)) {
                return true;
            }
            InterfaceSlot forearmSlot = arm == HumanoidArm.LEFT
                    ? InterfaceSlot.LEFT_FOREARM
                    : InterfaceSlot.RIGHT_FOREARM;
            OrganMountState mount = cap.getOrganMount(forearmSlot);
            return !cap.isSlotVanityHidden(armSlot) && (mount.hasInterface() || mount.hasOrgan());
        }).orElse(false);
    }

    public static AnimState evaluateLimbAnimState(AbstractClientPlayer player,
                                                  IBodyModificationCapability cap,
                                                  LimbState state) {
        if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC
                && state.getProstheticStack().is(ModTags.Items.MECH_TOOL_HANDS)) {
            int localMining = ToolHandClientHelper.getLocalMiningAnimCode(player);
            if (localMining == 2) {
                return AnimState.WORK_SAW;
            }
            if (localMining == 1) {
                return AnimState.WORK_DRILL;
            }
            if (cap != null && cap.getToolHandAnimTicks() > 0) {
                return switch (cap.getToolHandAnimState()) {
                    case 1 -> AnimState.WORK_DRILL;
                    case 2 -> AnimState.WORK_SAW;
                    case 3 -> AnimState.WORK_PROCESS_MAINHAND;
                    case 4 -> AnimState.MORPH_SWITCH;
                    case 5 -> AnimState.UNPOWERED_LOCK;
                    default -> AnimState.GEAR_IDLE;
                };
            }
            if (player != null && !ToolHandHandler.isToolHandActive(player)
                    && cap != null && PowerAndCoreLogic.getAvailableSU(player, cap) <= 0.0f) {
                return AnimState.UNPOWERED_LOCK;
            }
        }
        return evaluateLimbAnimState(state);
    }

    public static AnimState evaluateLimbAnimState(AbstractClientPlayer player, LimbState state) {
        return evaluateLimbAnimState(player, null, state);
    }

    public static AnimState evaluateLimbAnimState(LimbState state) {
        if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            if (state.getMaxStructuralDurability() > 0.0f
                    && (state.getStructuralDurability() / state.getMaxStructuralDurability()) < 0.25f) {
                return AnimState.LOW_DURABILITY_SPARK;
            }
            if (state.getMaxEnergy() > 0.0f
                    && (state.getEnergy() / state.getMaxEnergy()) > 0.90f) {
                return AnimState.OVERLOAD;
            }
            return AnimState.GEAR_IDLE;
        }
        return evaluateBioStabilityAnimState(state.getStability());
    }

    private static AnimState evaluateBioStabilityAnimState(float stability) {
        if (stability < 25.0f) {
            return AnimState.REJECTION_SPASM;
        }
        if (stability < 60.0f) {
            return AnimState.RESTLESS_TWITCH;
        }
        return AnimState.STEADY_PULSE;
    }

    public static AnimState evaluateOrganAnimState(OrganMountState mount, LimbState parentLimb) {
        ItemStack stack = mount.hasOrgan() ? mount.getOrganStack() : mount.getInterfaceStack();
        boolean isMech = stack.is(ModTags.Items.ORGANS_MECH) || stack.is(ModTags.Items.INTERFACES_MECHANICAL);
        if (isMech) {
            if (mount.getMaxLocalEnergy() > 0.0f && (mount.getLocalEnergy() / mount.getMaxLocalEnergy()) < 0.15f) {
                return AnimState.LOW_DURABILITY_SPARK;
            }
            if (mount.isActive() && mount.getMaxLocalEnergy() > 0.0f
                    && (mount.getLocalEnergy() / mount.getMaxLocalEnergy()) > 0.90f) {
                return AnimState.OVERLOAD;
            }
            return AnimState.GEAR_IDLE;
        }
        float stability = mount.getLocalStability();
        if (parentLimb != null && parentLimb.getTrackType() != LimbTrackType.MECH_PROSTHETIC) {
            stability = Math.min(stability, parentLimb.getStability());
        }
        return evaluateBioStabilityAnimState(stability);
    }

    public static String getBoneName(ProstheticSlot slot) {
        return switch (slot) {
            case LEFT_ARM, LEFT_HAND -> "leftArm";
            case RIGHT_ARM, RIGHT_HAND -> "rightArm";
            case LEFT_LEG, LEFT_FOOT -> "leftLeg";
            case RIGHT_LEG, RIGHT_FOOT -> "rightLeg";
        };
    }

    public static String getBoneName(InterfaceSlot slot) {
        return switch (slot) {
            case EYE, EAR -> "head";
            case LEFT_SHOULDER, LEFT_FOREARM -> "leftArm";
            case RIGHT_SHOULDER, RIGHT_FOREARM -> "rightArm";
            case CHEST, LEFT_ABDOMEN, RIGHT_ABDOMEN, BACK -> "body";
        };
    }

    private static ModelPart getModelPart(PlayerModel<AbstractClientPlayer> model, String boneName) {
        return switch (boneName) {
            case "head" -> model.head;
            case "body" -> model.body;
            case "leftArm" -> model.leftArm;
            case "rightArm" -> model.rightArm;
            case "leftLeg" -> model.leftLeg;
            case "rightLeg" -> model.rightLeg;
            default -> null;
        };
    }

    private static void applyProstheticSubOffset(PoseStack poseStack, ProstheticSlot slot) {
        if (slot.isHand() || slot.isFoot()) {
            poseStack.translate(0.0f, 0.375f, 0.0f);
        }
    }

    private static void applyOrganSubOffset(PoseStack poseStack, InterfaceSlot slot) {
        switch (slot) {
            case EYE -> poseStack.translate(0.0f, -0.125f, -0.25f);
            case EAR -> poseStack.translate(0.25f, -0.125f, 0.0f);
            case LEFT_SHOULDER, RIGHT_SHOULDER -> poseStack.translate(0.0f, -0.125f, 0.0f);
            case LEFT_FOREARM, RIGHT_FOREARM -> poseStack.translate(0.0f, 0.25f, 0.0f);
            case CHEST -> poseStack.translate(0.0f, -0.125f, -0.15f);
            case LEFT_ABDOMEN -> poseStack.translate(0.125f, 0.125f, -0.15f);
            case RIGHT_ABDOMEN -> poseStack.translate(-0.125f, 0.125f, -0.15f);
            case BACK -> poseStack.translate(0.0f, 0.0f, 0.18f);
        }
    }

    private static void applyAnimMotion(PoseStack poseStack, AnimState animState, float ageInTicks) {
        switch (animState) {
            case STEADY_PULSE -> {
                float s = 1.0f + 0.03f * Mth.sin(ageInTicks * 0.15f);
                poseStack.scale(s, s, s);
            }
            case RESTLESS_TWITCH -> {
                float j = 0.012f * Mth.sin(ageInTicks * 0.9f);
                poseStack.translate(j, 0.0f, -j);
            }
            case REJECTION_SPASM -> {
                float angle = 6.0f * Mth.sin(ageInTicks * 1.6f);
                poseStack.mulPose(Axis.ZP.rotationDegrees(angle));
            }
            case GEAR_IDLE -> {
                float s = 1.0f + 0.015f * Mth.sin(ageInTicks * 0.25f);
                poseStack.scale(s, s, s);
            }
            case OVERLOAD -> {
                float j = 0.015f * Mth.cos(ageInTicks * 1.4f);
                poseStack.translate(0.0f, j, 0.0f);
            }
            case LOW_DURABILITY_SPARK -> {
                float angle = 3.5f * Mth.sin(ageInTicks * 2.2f);
                poseStack.mulPose(Axis.XP.rotationDegrees(angle));
            }
            case UNPOWERED_LOCK -> {
                // Locked / unpowered: static pose
            }
            case MORPH_SWITCH -> {
                float s = 1.0f + 0.05f * Mth.sin(ageInTicks * 0.8f);
                poseStack.scale(s, s, s);
            }
            case WORK_DRILL -> {
                float j = 0.014f * Mth.sin(ageInTicks * 2.6f);
                poseStack.translate(j, -j, 0.0f);
            }
            case WORK_SAW -> {
                float angle = 5.0f * Mth.sin(ageInTicks * 2.4f);
                poseStack.mulPose(Axis.XP.rotationDegrees(angle));
            }
            case WORK_PROCESS_MAINHAND -> {
                float press = 0.015f * Mth.sin(ageInTicks * 1.2f);
                poseStack.translate(0.0f, press, 0.0f);
            }
        }
    }

    /**
     * Dispatch hook for GeckoLib {@code .geo.json} models and {@code .animation.json} clips
     * once art assets are delivered under {@code assets/lsobodymod/geo/<item_path>.geo.json}.
     */
    private static boolean tryRenderGeoModel(PoseStack poseStack,
                                             MultiBufferSource bufferSource,
                                             int packedLight,
                                             UUID playerUuid,
                                             String slotKey,
                                             String renderPass,
                                             ItemStack stack,
                                             IBodyModificationCapability cap,
                                             AnimState animState,
                                             float ageInTicks,
                                             boolean hideDistalSubBones) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        IBodyPartRenderSpec apiSpec = BodyModApi.getRenderSpec(stack);
        ResourceLocation geoLoc;
        ResourceLocation animLoc;
        ResourceLocation texLoc;
        ResourceLocation glowLoc;
        if (apiSpec != null && apiSpec.geoModel() != null) {
            geoLoc = apiSpec.geoModel();
            animLoc = apiSpec.animationFile();
            texLoc = apiSpec.texture() != null ? apiSpec.texture() : WHITE_TEXTURE;
            glowLoc = apiSpec.glowmaskTexture();
        } else {
            ResourceLocation modelId = MountTransformManager.INSTANCE.resolveModelId(stack);
            if (modelId == null) {
                return false;
            }
            geoLoc = new ResourceLocation(
                    modelId.getNamespace(),
                    "geo/" + modelId.getPath() + ".geo.json"
            );
            ResourceLocation animId = MountTransformManager.INSTANCE.resolveAnimationId(stack);
            animLoc = new ResourceLocation(
                    animId.getNamespace(),
                    "animations/" + animId.getPath() + ".animation.json"
            );
            ResourceLocation texId = MountTransformManager.INSTANCE.resolveTextureId(stack);
            texLoc = new ResourceLocation(
                    texId.getNamespace(),
                    "textures/geo/" + texId.getPath() + ".png"
            );
            glowLoc = new ResourceLocation(
                    texId.getNamespace(),
                    "textures/geo/" + texId.getPath() + "_glowmask.png"
            );
        }
        BakedGeoModel baked = GeckoLibCache.getBakedModels().get(geoLoc);
        if (baked == null) {
            return false;
        }
        BakedAnimations bakedAnims = animLoc != null ? GeckoLibCache.getBakedAnimations().get(animLoc) : null;
        Animation activeAnim = bakedAnims != null
                ? bakedAnims.getAnimation(animState.name().toLowerCase(Locale.ROOT))
                : null;
        Map<String, BoneAnimation> boneAnimMap = null;
        double animTick = 0.0;
        if (activeAnim != null && activeAnim.boneAnimations() != null && activeAnim.boneAnimations().length > 0) {
            boneAnimMap = new HashMap<>(activeAnim.boneAnimations().length);
            for (BoneAnimation ba : activeAnim.boneAnimations()) {
                boneAnimMap.put(ba.boneName(), ba);
            }
            if (activeAnim.length() > 0.0) {
                if (activeAnim.loopType() == Animation.LoopType.PLAY_ONCE
                        || activeAnim.loopType() == Animation.LoopType.HOLD_ON_LAST_FRAME) {
                    if (cap != null && cap.getToolHandAnimTicks() > 0) {
                        double clipLen = Math.max(1.0, activeAnim.length());
                        double remaining = Math.min(clipLen, cap.getToolHandAnimTicks());
                        double played = Math.max(0.0, (clipLen - remaining) + Minecraft.getInstance().getFrameTime());
                        animTick = Math.min(clipLen, played);
                    } else {
                        animTick = Math.min(activeAnim.length(), ageInTicks % Math.max(1.0, activeAnim.length()));
                    }
                } else {
                    animTick = ageInTicks % activeAnim.length();
                }
            }
        }


        boolean texExists = GEO_AVAILABILITY_CACHE.computeIfAbsent(
                texLoc,
                loc -> Minecraft.getInstance().getResourceManager().getResource(loc).isPresent()
        );
        ResourceLocation resolvedTex = texExists ? texLoc : WHITE_TEXTURE;

        // EntityCutoutNoCull preserves opaque pixel alpha cutouts and disables backface culling (NO_CULL)
        RenderType renderType = RenderType.entityCutoutNoCull(resolvedTex);
        VertexConsumer buffer = bufferSource.getBuffer(renderType);

        float[] tint = resolveGeoTint(stack);

        poseStack.pushPose();
        if (boneAnimMap == null) {
            applyAnimMotion(poseStack, animState, ageInTicks);
        }
        // Bridge Bedrock Y-up coordinates to Minecraft ModelPart Y-down coordinates
        poseStack.scale(1.0F, -1.0F, 1.0F);
        for (GeoBone bone : baked.topLevelBones()) {
            renderGeoBone(poseStack, bone, buffer, packedLight, OverlayTexture.NO_OVERLAY,
                    playerUuid, slotKey, renderPass, geoLoc, boneAnimMap, animState, animTick, ageInTicks, tint[0], tint[1], tint[2], hideDistalSubBones);
        }

        boolean glowExists = glowLoc != null && GEO_AVAILABILITY_CACHE.computeIfAbsent(
                glowLoc,
                loc -> Minecraft.getInstance().getResourceManager().getResource(loc).isPresent()
        );
        if (glowExists) {
            VertexConsumer glowBuffer = bufferSource.getBuffer(EmissiveRenderTypes.glowmaskNoCull(glowLoc));
            for (GeoBone bone : baked.topLevelBones()) {
                renderGeoBone(poseStack, bone, glowBuffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        playerUuid, slotKey, renderPass + "_glow", geoLoc, boneAnimMap, animState, animTick, ageInTicks, 1.0f, 1.0f, 1.0f, hideDistalSubBones);
            }
        }
        poseStack.popPose();
        return true;
    }

    private static float[] resolveGeoTint(ItemStack stack) {
        if (stack.getItem() instanceof com.lsobodymod.item.CraftedProstheticItem) {
            String matId = com.lsobodymod.item.CraftedProstheticItem.getMaterialId(stack);
            var mat = com.lsobodymod.data.CraftedProstheticMaterialManager.get(matId);
            if (mat != null) {
                int rgb = mat.tintColor();
                float r = ((rgb >> 16) & 0xFF) / 255.0f;
                float g = ((rgb >> 8) & 0xFF) / 255.0f;
                float b = (rgb & 0xFF) / 255.0f;
                String finish = mat.finishPreset();
                if ("matte".equals(finish)) {
                    r *= 0.92f; g *= 0.92f; b *= 0.92f;
                } else if ("oxidized".equals(finish)) {
                    r *= 0.85f; g *= 0.95f; b *= 0.88f;
                } else if ("arcane_conductive".equals(finish)) {
                    r = Math.min(1.0f, r * 1.08f);
                    b = Math.min(1.0f, b * 1.12f);
                }
                return new float[]{r, g, b};
            }
        }
        float[] configured = MountTransformManager.INSTANCE.resolveConfiguredTint(stack);
        if (configured != null) {
            return configured;
        }
        return new float[]{1.0f, 1.0f, 1.0f};
    }

    private static void renderGeoBone(PoseStack poseStack,
                                      GeoBone bone,
                                      VertexConsumer buffer,
                                      int packedLight,
                                      int packedOverlay,
                                      UUID playerUuid,
                                      String slotKey,
                                      String renderPass,
                                      ResourceLocation geoLoc,
                                      Map<String, BoneAnimation> boneAnimMap,
                                      AnimState animState,
                                      double animTick,
                                      float ageInTicks,
                                      float r, float g, float b,
                                      boolean hideDistalSubBones) {
        if (bone.isHidden() || Boolean.TRUE.equals(bone.shouldNeverRender())) {
            return;
        }
        if (hideDistalSubBones && ("bio_hand".equals(bone.getName()) || "foot_base".equals(bone.getName()))) {
            return;
        }
        BoneSnapshot snap = bone.getInitialSnapshot();
        BoneAnimation ba = boneAnimMap != null ? boneAnimMap.get(bone.getName()) : null;
        boolean modified = false;
        if (ba != null && snap != null) {
            applyBoneAnimation(bone, snap, ba, animTick, ProceduralMechAnimator.isProceduralSpinnerBone(bone.getName()));
            modified = true;
        }
        if (snap != null && ProceduralMechAnimator.applyProceduralBoneMotion(bone, snap, playerUuid, slotKey, renderPass, geoLoc, ba, animState, ageInTicks)) {
            modified = true;
        }
        try {
            poseStack.pushPose();
            RenderUtils.prepMatrixForBone(poseStack, bone);
            if (!bone.isHidingChildren()) {
                for (GeoCube cube : bone.getCubes()) {
                    poseStack.pushPose();
                    renderGeoCube(poseStack, cube, buffer, packedLight, packedOverlay, r, g, b);
                    poseStack.popPose();
                }
                for (GeoBone child : bone.getChildBones()) {
                    renderGeoBone(poseStack, child, buffer, packedLight, packedOverlay,
                            playerUuid, slotKey, renderPass, geoLoc, boneAnimMap, animState, animTick, ageInTicks, r, g, b, hideDistalSubBones);
                }
            }
            poseStack.popPose();
        } finally {
            if (modified && snap != null) {
                bone.setRotX(snap.getRotX());
                bone.setRotY(snap.getRotY());
                bone.setRotZ(snap.getRotZ());
                bone.setPosX(snap.getOffsetX());
                bone.setPosY(snap.getOffsetY());
                bone.setPosZ(snap.getOffsetZ());
                bone.setScaleX(snap.getScaleX());
                bone.setScaleY(snap.getScaleY());
                bone.setScaleZ(snap.getScaleZ());
            }
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void applyBoneAnimation(GeoBone bone, BoneSnapshot snap, BoneAnimation ba, double animTick, boolean skipRotation) {
        KeyframeStack rot = ba.rotationKeyFrames();
        if (rot != null && !skipRotation) {
            bone.setRotX(snap.getRotX() + (float) sampleKeyframes(rot.xKeyframes(), animTick, 0.0));
            bone.setRotY(snap.getRotY() + (float) sampleKeyframes(rot.yKeyframes(), animTick, 0.0));
            bone.setRotZ(snap.getRotZ() + (float) sampleKeyframes(rot.zKeyframes(), animTick, 0.0));
        }
        KeyframeStack pos = ba.positionKeyFrames();
        if (pos != null) {
            bone.setPosX(snap.getOffsetX() + (float) sampleKeyframes(pos.xKeyframes(), animTick, 0.0));
            bone.setPosY(snap.getOffsetY() + (float) sampleKeyframes(pos.yKeyframes(), animTick, 0.0));
            bone.setPosZ(snap.getOffsetZ() + (float) sampleKeyframes(pos.zKeyframes(), animTick, 0.0));
        }
        KeyframeStack scale = ba.scaleKeyFrames();
        if (scale != null) {
            bone.setScaleX(snap.getScaleX() * (float) sampleKeyframes(scale.xKeyframes(), animTick, 1.0));
            bone.setScaleY(snap.getScaleY() * (float) sampleKeyframes(scale.yKeyframes(), animTick, 1.0));
            bone.setScaleZ(snap.getScaleZ() * (float) sampleKeyframes(scale.zKeyframes(), animTick, 1.0));
        }
    }

    @SuppressWarnings("rawtypes")
    private static double sampleKeyframes(List frames, double animTick, double defaultVal) {
        if (frames == null || frames.isEmpty()) {
            return defaultVal;
        }
        resolveKeyframeReflection();
        double elapsed = 0.0;
        for (int i = 0; i < frames.size(); i++) {
            Keyframe kf = (Keyframe) frames.get(i);
            double len = kf.length();
            if (animTick <= elapsed + len || i == frames.size() - 1) {
                double startVal = evalKeyframeValue(kfStartValueMethod, kf, defaultVal);
                double endVal = evalKeyframeValue(kfEndValueMethod, kf, startVal);
                if (len <= 0.0) {
                    return endVal;
                }
                double localTick = Mth.clamp(animTick - elapsed, 0.0, len);
                EasingType easing = kf.easingType() != null ? kf.easingType() : EasingType.LINEAR;
                return easing.apply(new AnimationPoint(kf, localTick, len, startVal, endVal));
            }
            elapsed += len;
        }
        return defaultVal;
    }

    private static void resolveKeyframeReflection() {
        if (reflectionResolved) {
            return;
        }
        try {
            kfStartValueMethod = Keyframe.class.getMethod("startValue");
            kfEndValueMethod = Keyframe.class.getMethod("endValue");
        } catch (ReflectiveOperationException e) {
            LSOBodyMod.LOGGER.warn("[BodyModRenderLayer] Failed to resolve Keyframe value getters: {}", e.getMessage());
        }
        reflectionResolved = true;
    }

    private static double evalKeyframeValue(Method getter, Object kf, double fallback) {
        if (getter == null || kf == null) {
            return fallback;
        }
        try {
            Object valObj = getter.invoke(kf);
            if (valObj == null) {
                return fallback;
            }
            if (valObj instanceof Number num) {
                return num.doubleValue();
            }
            Optional<Method> getMethodOpt = VALUE_GETTER_CACHE.computeIfAbsent(valObj.getClass(), cls -> {
                try {
                    Method m = cls.getMethod("get");
                    m.setAccessible(true);
                    return Optional.of(m);
                } catch (ReflectiveOperationException ignored) {
                    return Optional.empty();
                }
            });
            if (getMethodOpt.isPresent()) {
                Object res = getMethodOpt.get().invoke(valObj);
                if (res instanceof Number num) {
                    return num.doubleValue();
                }
            }
        } catch (ReflectiveOperationException ignored) {
        }
        return fallback;
    }

    @SuppressWarnings("rawtypes")
    static double getKeyframeMagnitude(List frames) {
        if (frames == null || frames.isEmpty()) {
            return 0.0;
        }
        resolveKeyframeReflection();
        double maxMag = 0.0;
        for (Object obj : frames) {
            double s = Math.abs(evalKeyframeValue(kfStartValueMethod, obj, 0.0));
            double e = Math.abs(evalKeyframeValue(kfEndValueMethod, obj, 0.0));
            maxMag = Math.max(maxMag, Math.max(s, e));
        }
        return maxMag;
    }

    @SuppressWarnings("rawtypes")
    static boolean hasNonZeroKeyframeMotion(List frames) {
        return getKeyframeMagnitude(frames) > 1e-4;
    }

    private static void renderGeoCube(PoseStack poseStack,
                                      GeoCube cube,
                                      VertexConsumer buffer,
                                      int packedLight,
                                      int packedOverlay,
                                      float r, float g, float b) {
        RenderUtils.translateToPivotPoint(poseStack, cube);
        RenderUtils.rotateMatrixAroundCube(poseStack, cube);
        RenderUtils.translateAwayFromPivotPoint(poseStack, cube);

        Matrix4f poseMatrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();

        for (GeoQuad quad : cube.quads()) {
            if (quad == null) {
                continue;
            }
            Vector3f normal = normalMatrix.transform(new Vector3f(quad.normal()));
            RenderUtils.fixInvertedFlatCube(cube, normal);
            for (GeoVertex vertex : quad.vertices()) {
                Vector3f pos = vertex.position();
                buffer.vertex(poseMatrix, pos.x(), pos.y(), pos.z())
                        .color(r, g, b, 1.0f)
                        .uv(vertex.texU(), vertex.texV())
                        .overlayCoords(packedOverlay)
                        .uv2(packedLight)
                        .normal(normal.x(), normal.y(), normal.z())
                        .endVertex();
            }
        }
    }

    public static void clearGeoCache() {
        GEO_AVAILABILITY_CACHE.clear();
        ProceduralMechAnimator.clearCache();
    }

    private static void renderProstheticPlaceholder(PoseStack poseStack,
                                                    MultiBufferSource bufferSource,
                                                    int packedLight,
                                                    ProstheticSlot slot,
                                                    LimbState state,
                                                    AnimState animState,
                                                    float ageInTicks) {
        float halfW = (slot.isHand() || slot.isFoot()) ? 0.13f : 0.15f;
        float halfH = (slot.isHand() || slot.isFoot()) ? 0.13f : 0.32f;

        float r, g, b, a;
        if (state.isAmputated()) {
            r = 0.85f; g = 0.12f; b = 0.12f; a = 0.45f;
        } else if (state.getTrackType() == LimbTrackType.MECH_PROSTHETIC) {
            if (animState == AnimState.LOW_DURABILITY_SPARK && ((int) (ageInTicks * 0.5f) % 2 == 0)) {
                r = 1.0f; g = 0.65f; b = 0.1f; a = 0.65f;
            } else if (animState == AnimState.OVERLOAD) {
                r = 0.25f; g = 0.85f; b = 0.95f; a = 0.60f;
            } else {
                r = 0.78f; g = 0.62f; b = 0.25f; a = 0.55f;
            }
        } else {
            if (animState == AnimState.REJECTION_SPASM) {
                r = 0.90f; g = 0.15f; b = 0.35f; a = 0.65f;
            } else if (animState == AnimState.RESTLESS_TWITCH) {
                r = 0.75f; g = 0.35f; b = 0.45f; a = 0.55f;
            } else {
                r = 0.45f; g = 0.72f; b = 0.35f; a = 0.50f;
            }
        }

        renderPlaceholderBox(poseStack, bufferSource, packedLight, halfW, halfH, halfW, r, g, b, a);
    }

    private static void renderOrganPlaceholder(PoseStack poseStack,
                                               MultiBufferSource bufferSource,
                                               int packedLight,
                                               InterfaceSlot slot,
                                               OrganMountState mount,
                                               AnimState animState,
                                               float ageInTicks) {
        float half = 0.09f;
        float r, g, b, a;
        if (mount.hasOrgan()) {
            if (animState == AnimState.LOW_DURABILITY_SPARK && ((int) (ageInTicks * 0.5f) % 2 == 0)) {
                r = 1.0f; g = 0.55f; b = 0.15f; a = 0.75f;
            } else if (mount.isActive()) {
                r = 0.25f; g = 0.90f; b = 0.65f; a = 0.70f;
            } else {
                r = 0.55f; g = 0.55f; b = 0.75f; a = 0.60f;
            }
        } else {
            // Interface only (empty organ socket)
            r = 0.70f; g = 0.70f; b = 0.70f; a = 0.40f;
        }
        renderPlaceholderBox(poseStack, bufferSource, packedLight, half, half, half, r, g, b, a);
    }

    private static void renderPlaceholderBox(PoseStack poseStack,
                                             MultiBufferSource bufferSource,
                                             int packedLight,
                                             float hx, float hy, float hz,
                                             float r, float g, float b, float a) {
        VertexConsumer lineConsumer = bufferSource.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(poseStack, lineConsumer, -hx, -hy, -hz, hx, hy, hz, r, g, b, 0.95f);

        VertexConsumer solidConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEXTURE));
        Matrix4f mat = poseStack.last().pose();
        emitQuad(solidConsumer, mat, -hx, -hy, -hz, hx, -hy, -hz, hx, hy, -hz, -hx, hy, -hz, 0, 0, -1, r, g, b, a, packedLight);
        emitQuad(solidConsumer, mat, hx, -hy, hz, -hx, -hy, hz, -hx, hy, hz, hx, hy, hz, 0, 0, 1, r, g, b, a, packedLight);
        emitQuad(solidConsumer, mat, -hx, -hy, hz, -hx, -hy, -hz, -hx, hy, -hz, -hx, hy, hz, -1, 0, 0, r, g, b, a, packedLight);
        emitQuad(solidConsumer, mat, hx, -hy, -hz, hx, -hy, hz, hx, hy, hz, hx, hy, -hz, 1, 0, 0, r, g, b, a, packedLight);
        emitQuad(solidConsumer, mat, -hx, hy, -hz, hx, hy, -hz, hx, hy, hz, -hx, hy, hz, 0, 1, 0, r, g, b, a, packedLight);
        emitQuad(solidConsumer, mat, -hx, -hy, hz, hx, -hy, hz, hx, -hy, -hz, -hx, -hy, -hz, 0, -1, 0, r, g, b, a, packedLight);
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f mat,
                                 float x1, float y1, float z1,
                                 float x2, float y2, float z2,
                                 float x3, float y3, float z3,
                                 float x4, float y4, float z4,
                                 float nx, float ny, float nz,
                                 float r, float g, float b, float a,
                                 int light) {
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
        vc.vertex(mat, x4, y4, z4).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nx, ny, nz).endVertex();
    }

    private static final class EmissiveRenderTypes extends RenderStateShard {
        private static final Function<ResourceLocation, RenderType> GLOWMASK_NO_CULL = Util.memoize(tex ->
                RenderType.create(
                        "lsobodymod_glowmask_nocull",
                        DefaultVertexFormat.NEW_ENTITY,
                        VertexFormat.Mode.QUADS,
                        256,
                        false,
                        true,
                        RenderType.CompositeState.builder()
                                .setShaderState(RENDERTYPE_EYES_SHADER)
                                .setTextureState(new TextureStateShard(tex, false, false))
                                .setTransparencyState(ADDITIVE_TRANSPARENCY)
                                .setCullState(NO_CULL)
                                .setWriteMaskState(COLOR_WRITE)
                                .createCompositeState(false)
                )
        );

        private EmissiveRenderTypes() {
            super("lsobodymod_emissive", () -> {}, () -> {});
        }

        private static RenderType glowmaskNoCull(ResourceLocation tex) {
            return GLOWMASK_NO_CULL.apply(tex);
        }
    }
}
