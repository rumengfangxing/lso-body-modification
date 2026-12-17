package com.lsobodymod.client.render;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.keyframe.BoneAnimation;
import software.bernie.geckolib.core.keyframe.KeyframeStack;
import software.bernie.geckolib.core.state.BoneSnapshot;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Create-inspired procedural inertial animation driver ({@code VelocitySpinner} + damped springs)
 * for mechanical prosthetic and organ sub-bones ({@code saw_blade}, {@code drill_bit},
 * {@code gear_main}, {@code gear_sub}, {@code drive_shaft}, {@code induction_ring},
 * {@code discharge_ring}, {@code piston_rod}, {@code press_head}, {@code jaw_front}/{@code jaw_back}).
 * <p>
 * Completely independent of GeckoLib's internal {@code IValue}/{@code MathValue} reflection and
 * PlayerAnimator, giving smooth acceleration ramp-up on work/overload and inertial coast-down on stop.
 */
public final class ProceduralMechAnimator {
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    private static final Map<String, SpinnerState> SPINNERS = new ConcurrentHashMap<>();

    private ProceduralMechAnimator() {
    }

    public static void clearCache() {
        SPINNERS.clear();
    }

    /**
     * Returns true if this bone's rotation should be driven by the inertial procedural spinner
     * instead of a rigid keyframe loop.
     */
    public static boolean isProceduralSpinnerBone(String boneName) {
        if (boneName == null) {
            return false;
        }
        return switch (boneName) {
            case "saw_blade", "drill_bit", "gear_main", "gear_sub",
                 "drive_shaft", "induction_ring", "discharge_ring" -> true;
            default -> false;
        };
    }

    /**
     * Applies smooth inertial rotation (for spinning blades/drills/gears) or damped reciprocation
     * (for pistons/jaws) directly to the {@link GeoBone}.
     *
     * @return true if this method modified the bone (so the caller knows to restore {@code snap} afterward)
     */
    public static boolean applyProceduralBoneMotion(GeoBone bone,
                                                    BoneSnapshot snap,
                                                    ResourceLocation geoLoc,
                                                    @Nullable BoneAnimation ba,
                                                    BodyModRenderLayer.AnimState animState,
                                                    float ageInTicks) {
        if (bone == null || snap == null || animState == null) {
            return false;
        }
        String name = bone.getName();
        if (isProceduralSpinnerBone(name)) {
            float targetRadPerTick = resolveTargetAngularSpeed(name, animState, ageInTicks);
            String key = (geoLoc != null ? geoLoc.toString() : "unknown") + "#" + name;
            SpinnerState state = SPINNERS.computeIfAbsent(key, k -> new SpinnerState());
            float angleRad = state.advance(ageInTicks, targetRadPerTick);
            Axis axis = resolveSpinAxis(name, ba);
            switch (axis) {
                case X -> bone.setRotX(snap.getRotX() + angleRad);
                case Y -> bone.setRotY(snap.getRotY() + angleRad);
                case Z -> bone.setRotZ(snap.getRotZ() + angleRad);
            }
            return true;
        }

        // Subtle spring-like reciprocation for mechanical pistons / crusher jaws when working or overloading
        if ("piston_rod".equals(name) || "piston_right".equals(name)) {
            float amp = switch (animState) {
                case OVERLOAD -> 0.85f;
                case WORK_DRILL, WORK_SAW, WORK_PROCESS_MAINHAND -> 0.65f;
                case GEAR_IDLE -> 0.30f;
                case LOW_DURABILITY_SPARK -> 0.25f;
                default -> 0.0f;
            };
            if (amp > 0.0f) {
                float freq = animState == BodyModRenderLayer.AnimState.OVERLOAD ? 0.55f : 0.28f;
                float phase = "piston_right".equals(name) ? (float) Math.PI : 0.0f;
                float offset = (0.5f + 0.5f * Mth.sin(ageInTicks * freq + phase)) * amp;
                bone.setPosY(snap.getOffsetY() + offset);
                return true;
            }
        } else if ("press_head".equals(name) && animState == BodyModRenderLayer.AnimState.WORK_PROCESS_MAINHAND) {
            float stroke = Math.abs(Mth.sin(ageInTicks * 0.52f)) * 1.4f;
            bone.setPosY(snap.getOffsetY() - stroke);
            return true;
        } else if ("jaw_front".equals(name) || "jaw_back".equals(name)) {
            float degAmp = switch (animState) {
                case OVERLOAD -> 18.0f;
                case WORK_SAW -> 14.0f;
                case GEAR_IDLE -> 5.0f;
                default -> 0.0f;
            };
            if (degAmp > 0.0f) {
                float sign = "jaw_front".equals(name) ? 1.0f : -1.0f;
                float freq = animState == BodyModRenderLayer.AnimState.OVERLOAD ? 0.45f : 0.16f;
                float rad = sign * (0.5f + 0.5f * Mth.sin(ageInTicks * freq)) * degAmp * DEG_TO_RAD;
                bone.setRotX(snap.getRotX() + rad);
                return true;
            }
        }

        return false;
    }

    /**
     * Returns target angular velocity in radians per tick (20 ticks = 1 second).
     */
    private static float resolveTargetAngularSpeed(String boneName,
                                                   BodyModRenderLayer.AnimState state,
                                                   float ageInTicks) {
        if (state == BodyModRenderLayer.AnimState.UNPOWERED_LOCK) {
            return 0.0f;
        }

        float degPerSec;
        switch (boneName) {
            case "saw_blade" -> degPerSec = switch (state) {
                case WORK_SAW -> 1620.0f;
                case OVERLOAD -> 1080.0f;
                case MORPH_SWITCH -> 540.0f;
                case GEAR_IDLE -> 150.0f;
                case LOW_DURABILITY_SPARK -> (Mth.sin(ageInTicks * 0.8f) > 0.0f) ? 240.0f : 20.0f;
                default -> 90.0f;
            };
            case "drill_bit" -> degPerSec = switch (state) {
                case WORK_DRILL -> 1800.0f;
                case OVERLOAD -> 1260.0f;
                case MORPH_SWITCH -> 540.0f;
                case GEAR_IDLE -> 180.0f;
                case LOW_DURABILITY_SPARK -> (Mth.sin(ageInTicks * 0.9f) > 0.0f) ? 260.0f : 30.0f;
                default -> 90.0f;
            };
            case "gear_sub" -> degPerSec = switch (state) {
                case WORK_SAW, WORK_DRILL, WORK_PROCESS_MAINHAND -> -960.0f;
                case OVERLOAD -> -1080.0f;
                case GEAR_IDLE -> -240.0f;
                case LOW_DURABILITY_SPARK -> -65.0f;
                default -> -180.0f;
            };
            case "drive_shaft", "induction_ring", "discharge_ring" -> degPerSec = switch (state) {
                case OVERLOAD -> 720.0f;
                case WORK_SAW, WORK_DRILL, WORK_PROCESS_MAINHAND -> 540.0f;
                case GEAR_IDLE -> 180.0f;
                case LOW_DURABILITY_SPARK -> 45.0f;
                default -> 140.0f;
            };
            default -> // gear_main (including crusher_saw_claw main circular saw)
                    degPerSec = switch (state) {
                        case WORK_SAW, WORK_DRILL, WORK_PROCESS_MAINHAND -> 1260.0f;
                        case OVERLOAD -> 960.0f;
                        case MORPH_SWITCH -> 420.0f;
                        case GEAR_IDLE -> 240.0f;
                        case LOW_DURABILITY_SPARK -> (Mth.sin(ageInTicks * 0.7f) > 0.0f) ? 140.0f : 15.0f;
                        default -> 180.0f;
                    };
        }

        // Convert degrees/second -> radians/tick (20 ticks/sec)
        return (degPerSec / 20.0f) * DEG_TO_RAD;
    }

    /**
     * Infers the primary rotation axis from the bone's baked animation keyframes when available,
     * falling back to canonical per-bone axis conventions so no gear or blade ever spins sideways.
     */
    @SuppressWarnings("rawtypes")
    private static Axis resolveSpinAxis(String boneName, @Nullable BoneAnimation ba) {
        if ("drill_bit".equals(boneName) || "drive_shaft".equals(boneName)) {
            return Axis.Y;
        }
        if ("saw_blade".equals(boneName)) {
            return Axis.X;
        }
        if ("induction_ring".equals(boneName) || "discharge_ring".equals(boneName)) {
            return Axis.Z;
        }
        if (ba != null && ba.rotationKeyFrames() != null) {
            KeyframeStack rot = ba.rotationKeyFrames();
            boolean hasX = rot.xKeyframes() != null && !rot.xKeyframes().isEmpty();
            boolean hasY = rot.yKeyframes() != null && !rot.yKeyframes().isEmpty();
            boolean hasZ = rot.zKeyframes() != null && !rot.zKeyframes().isEmpty();
            if (hasZ && !hasX && !hasY) {
                return Axis.Z;
            }
            if (hasY && !hasX && !hasZ) {
                return Axis.Y;
            }
            if (hasX) {
                return Axis.X;
            }
        }
        return Axis.X;
    }

    private enum Axis {
        X, Y, Z
    }

    /**
     * Smooth inertial angular-velocity integrator (Create LerpedFloat style).
     */
    private static final class SpinnerState {
        private float lastAgeInTicks = -1.0f;
        private float currentSpeed = 0.0f;
        private float angleRad = 0.0f;

        float advance(float ageInTicks, float targetSpeed) {
            if (lastAgeInTicks < 0.0f || ageInTicks < lastAgeInTicks) {
                lastAgeInTicks = ageInTicks;
                currentSpeed = targetSpeed;
                return angleRad;
            }
            float dt = ageInTicks - lastAgeInTicks;
            if (dt <= 0.0001f) {
                return angleRad;
            }
            // Cap dt on lag spikes or dimension switches so blades don't jump wildly
            dt = Math.min(dt, 4.0f);
            lastAgeInTicks = ageInTicks;

            // Faster acceleration when spinning up, smoother inertial coast-down when decelerating
            float responsiveness = Math.abs(targetSpeed) >= Math.abs(currentSpeed) ? 0.35f : 0.14f;
            float alpha = 1.0f - (float) Math.exp(-responsiveness * dt);
            currentSpeed = Mth.lerp(alpha, currentSpeed, targetSpeed);
            if (Math.abs(targetSpeed) < 0.0001f && Math.abs(currentSpeed) < 0.002f) {
                currentSpeed = 0.0f;
            }
            angleRad = (angleRad + currentSpeed * dt) % (float) (Math.PI * 2.0);
            return angleRad;
        }
    }
}
