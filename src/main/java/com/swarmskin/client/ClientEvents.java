package com.swarmskin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import com.swarmskin.Net;
import com.swarmskin.State;
import com.swarmskin.SwarmSkin;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Pose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.util.MovementInput;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockRayTraceResult;
import net.minecraft.util.math.EntityRayTraceResult;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ClientEvents {
    public static final KeyBinding KEY_POWER = new KeyBinding("key.swarmskin.power", GLFW.GLFW_KEY_V, "key.categories.swarmskin");
    public static final KeyBinding KEY_TRANSFER = new KeyBinding("key.swarmskin.transfer", GLFW.GLFW_KEY_J, "key.categories.swarmskin");
    public static final KeyBinding KEY_CLIMB = new KeyBinding("key.swarmskin.climb", GLFW.GLFW_KEY_G, "key.categories.swarmskin");
    public static final KeyBinding KEY_BLOCK = new KeyBinding("key.swarmskin.block", GLFW.GLFW_KEY_B, "key.categories.swarmskin");

    public static final Map<UUID, SwarmRenderer.Swarm> SWARMS = new HashMap<>();
    public static final Map<UUID, Entity> MOBS = new HashMap<>();

    private static boolean aiming = false;
    private static Vector3d aimPos = null;
    private static int squeezeTicks = 0;
    private static SwarmRenderer.Swarm ghost = null;

    public static void init() {
        ClientRegistry.registerKeyBinding(KEY_POWER);
        ClientRegistry.registerKeyBinding(KEY_TRANSFER);
        ClientRegistry.registerKeyBinding(KEY_CLIMB);
        ClientRegistry.registerKeyBinding(KEY_BLOCK);
        MinecraftForge.EVENT_BUS.register(new ClientEvents());
    }

    // ================================================================================== acciones

    private static void sendAction(int action, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return;
        }
        if (SwarmSkin.serverPresent) {
            Net.CH.sendToServer(new Net.C2SAction(action, x, y, z));
            return;
        }
        // Servidor sin el mod: solo cambios visuales, solo tu los ves.
        State s = SwarmSkin.CLIENT.computeIfAbsent(p.getUUID(), k -> new State());
        switch (action) {
            case Net.C2SAction.POWER:
                s.form = s.form == State.SWARM ? State.HUMAN : State.SWARM;
                break;
            case Net.C2SAction.CLIMB:
                if (s.form == State.SWARM) s.form = State.CLIMB;
                else if (s.form == State.CLIMB) s.form = State.SWARM;
                break;
            case Net.C2SAction.BLOCK:
                if (s.form == State.BLOCK) {
                    s.form = State.SWARM;
                } else if (s.form == State.SWARM && p.getMainHandItem().getItem() instanceof BlockItem) {
                    Block b = ((BlockItem) p.getMainHandItem().getItem()).getBlock();
                    s.form = State.BLOCK;
                    s.blockId = Block.getId(b.defaultBlockState());
                }
                break;
            default:
                break;
        }
        if (s.form == State.HUMAN) {
            SwarmSkin.CLIENT.remove(p.getUUID());
        }
        MOBS.remove(p.getUUID());
    }

    private static void morph(Entity t) {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return;
        }
        if (SwarmSkin.serverPresent) {
            Net.CH.sendToServer(new Net.C2SMorph(t.getId()));
            return;
        }
        ResourceLocation rl = t.getType().getRegistryName();
        if (rl == null) {
            return;
        }
        State s = SwarmSkin.CLIENT.computeIfAbsent(p.getUUID(), k -> new State());
        s.form = State.MOB;
        s.mobId = rl.toString();
        s.mobTag = State.snapshot(t);
        s.blockId = 0;
        MOBS.remove(p.getUUID());
    }

    // ================================================================================== tick

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.level == null || mc.getConnection() == null) {
            SwarmSkin.serverPresent = false;
            aiming = false;
            return;
        }
        SwarmSkin.serverPresent = Net.CH.isRemotePresent(mc.getConnection().getConnection());

        State s = SwarmSkin.CLIENT.get(p.getUUID());
        int form = s == null ? State.HUMAN : s.form;

        while (KEY_POWER.consumeClick()) {
            aiming = false;
            sendAction(Net.C2SAction.POWER, 0, 0, 0);
        }
        while (KEY_BLOCK.consumeClick()) {
            aiming = false;
            sendAction(Net.C2SAction.BLOCK, 0, 0, 0);
        }
        while (KEY_CLIMB.consumeClick()) {
            aiming = false;
            sendAction(Net.C2SAction.CLIMB, 0, 0, 0);
        }
        while (KEY_TRANSFER.consumeClick()) {
            if (form == State.SWARM && p.getPose() == Pose.STANDING && SwarmSkin.serverPresent) {
                if (!aiming) {
                    aiming = true;
                } else {
                    if (aimPos != null) {
                        sendAction(Net.C2SAction.TRANSFER, aimPos.x, aimPos.y, aimPos.z);
                    }
                    aiming = false;
                }
            }
        }
        if (form != State.SWARM) {
            aiming = false;
        }

        // Atravesar bloques finos: seguir caminando contra ellos como enjambre
        if (form == State.SWARM && SwarmSkin.serverPresent && p.horizontalCollision && mc.options.keyUp.isDown()) {
            squeezeTicks++;
            if (squeezeTicks >= 6) {
                Direction d = p.getDirection();
                sendAction(Net.C2SAction.SQUEEZE, d.get2DDataValue(), 0, 0);
                squeezeTicks = -20; // pausa antes de volver a intentarlo
            }
        } else if (squeezeTicks > 0) {
            squeezeTicks = 0;
        } else if (squeezeTicks < 0) {
            squeezeTicks++;
        }

        // Slime: se pega a las paredes, sube con W / salto, baja con shift, y nunca cae
        if (form == State.CLIMB && SwarmSkin.serverPresent) {
            boolean wall = !p.level.noCollision(p, p.getBoundingBox().inflate(0.12D, 0.0D, 0.12D));
            if (wall) {
                Vector3d m = p.getDeltaMovement();
                double vy = 0.0D;
                if (mc.options.keyUp.isDown() || mc.options.keyJump.isDown()) {
                    vy = 0.28D;
                } else if (mc.options.keyShift.isDown()) {
                    vy = -0.25D;
                }
                p.setDeltaMovement(m.x, vy, m.z);
                p.fallDistance = 0.0F;
            }
        }
    }

    // ================================================================================== input

    /** Como bloque no te puedes mover. */
    @SubscribeEvent
    public void onInput(InputUpdateEvent e) {
        State s = SwarmSkin.CLIENT.get(e.getPlayer().getUUID());
        if (s != null && s.form == State.BLOCK) {
            MovementInput m = e.getMovementInput();
            m.forwardImpulse = 0.0F;
            m.leftImpulse = 0.0F;
            m.jumping = false;
        }
    }

    @SubscribeEvent
    public void onClick(InputEvent.ClickInputEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return;
        }
        if (aiming && e.isAttack()) { // clic izquierdo cancela la transferencia
            aiming = false;
            e.setCanceled(true);
            e.setSwingHand(false);
            return;
        }
        State s = SwarmSkin.CLIENT.get(p.getUUID());
        if (s == null || s.form == State.HUMAN) {
            return;
        }
        // clic derecho a un mob = convertirse en ese mob
        if (e.isUseItem() && mc.hitResult instanceof EntityRayTraceResult) {
            Entity t = ((EntityRayTraceResult) mc.hitResult).getEntity();
            if (t instanceof LivingEntity && !(t instanceof PlayerEntity) && t.getType() != EntityType.ENDER_DRAGON) {
                e.setCanceled(true);
                e.setSwingHand(false);
                morph(t);
            }
        }
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggedOutEvent e) {
        SwarmSkin.CLIENT.clear();
        SwarmSkin.serverPresent = false;
        SWARMS.clear();
        MOBS.clear();
        ghost = null;
        aiming = false;
        aimPos = null;
    }

    // ================================================================================== fantasma de la transferencia

    @SubscribeEvent
    public void onWorldLast(RenderWorldLastEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity p = mc.player;
        aimPos = null;
        if (!aiming || p == null) {
            return;
        }
        State s = SwarmSkin.CLIENT.get(p.getUUID());
        if (s == null || s.form != State.SWARM) {
            aiming = false;
            return;
        }
        RayTraceResult r = p.pick(50.0D, e.getPartialTicks(), false);
        if (r.getType() != RayTraceResult.Type.BLOCK) {
            return;
        }
        BlockRayTraceResult br = (BlockRayTraceResult) r;
        Vector3d loc = br.getLocation();
        Direction f = br.getDirection();
        double x = loc.x + f.getStepX() * 0.35D;
        double y = loc.y + (f == Direction.DOWN ? -1.8D : 0.0D);
        double z = loc.z + f.getStepZ() * 0.35D;
        AxisAlignedBB bb = p.getBoundingBox().move(x - p.getX(), y - p.getY(), z - p.getZ());
        if (p.level.noCollision(p, bb)) {
            aimPos = new Vector3d(x, y, z);
        } else if (p.level.noCollision(p, bb.move(0.0D, 1.0D, 0.0D))) {
            aimPos = new Vector3d(x, y + 1.0D, z);
        }
        if (aimPos == null || !(p instanceof AbstractClientPlayerEntity)) {
            return;
        }

        boolean slim = SwarmRenderer.isSlim(p);
        if (ghost == null || ghost.slim != slim) {
            ghost = new SwarmRenderer.Swarm(slim);
        }
        ResourceLocation tex = ((AbstractClientPlayerEntity) p).getSkinTextureLocation();
        MatrixStack ms = e.getMatrixStack();
        Vector3d cam = mc.gameRenderer.getMainCamera().getPosition();
        IRenderTypeBuffer.Impl buf = mc.renderBuffers().bufferSource();
        ms.pushPose();
        ms.translate(aimPos.x - cam.x, aimPos.y - cam.y, aimPos.z - cam.z);
        IVertexBuilder vb = buf.getBuffer(RenderType.entityTranslucent(tex));
        ghost.draw(ms, vb, 15728880, p.yBodyRot, 0.0F, 0.0F, false, 110, 170, 255, 140);
        ms.popPose();
        buf.endBatch();
    }

    // ================================================================================== render del jugador

    @SubscribeEvent
    public void onRenderPlayer(RenderPlayerEvent.Pre e) {
        PlayerEntity p = e.getPlayer();
        State s = SwarmSkin.CLIENT.get(p.getUUID());
        if (s == null || s.form == State.HUMAN || p.isSpectator() || !(p instanceof AbstractClientPlayerEntity)) {
            SWARMS.remove(p.getUUID());
            MOBS.remove(p.getUUID());
            return;
        }
        e.setCanceled(true);
        if (p.isInvisible()) {
            return;
        }

        float pt = e.getPartialRenderTick();
        MatrixStack ms = e.getMatrixStack();
        IRenderTypeBuffer buf = e.getBuffers();
        int light = e.getLight();

        boolean slim = SwarmRenderer.isSlim(p);
        SwarmRenderer.Swarm sw = SWARMS.get(p.getUUID());
        if (sw == null || sw.slim != slim) {
            sw = new SwarmRenderer.Swarm(slim);
            SWARMS.put(p.getUUID(), sw);
        }
        sw.update(p, pt, s.form == State.CLIMB);

        if (s.form == State.BLOCK && renderBlock(s, ms, buf, light)) {
            return;
        }
        if (s.form == State.MOB && renderMob(p, s, sw, pt, ms, buf, light)) {
            return;
        }

        float bodyYaw = lerpAngle(p.yBodyRotO, p.yBodyRot, pt);
        float headYaw = lerpAngle(p.yHeadRotO, p.yHeadRot, pt);
        float rel = Math.max(-75.0F, Math.min(75.0F, wrap(headYaw - bodyYaw)));
        float pitch = p.xRotO + (p.xRot - p.xRotO) * pt;
        ResourceLocation tex = ((AbstractClientPlayerEntity) p).getSkinTextureLocation();
        IVertexBuilder vb = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
        sw.draw(ms, vb, light, bodyYaw, rel, pitch, true, 255, 255, 255, 255);
    }

    private boolean renderBlock(State s, MatrixStack ms, IRenderTypeBuffer buf, int light) {
        try {
            BlockState bs = Block.stateById(s.blockId);
            ItemStack stack = new ItemStack(bs.getBlock());
            if (stack.isEmpty()) {
                return false;
            }
            Minecraft mc = Minecraft.getInstance();
            ms.pushPose();
            ms.translate(0.0D, 0.5D, 0.0D);
            mc.getItemRenderer().renderStatic(stack, ItemCameraTransforms.TransformType.NONE, light,
                    OverlayTexture.NO_OVERLAY, ms, buf);
            ms.popPose();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean renderMob(PlayerEntity p, State s, SwarmRenderer.Swarm sw, float pt, MatrixStack ms,
                              IRenderTypeBuffer buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        Entity m = MOBS.get(p.getUUID());
        if (m == null || m.level != mc.level) {
            try {
                EntityType<?> t = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(s.mobId));
                if (t == null) {
                    return false;
                }
                m = t.create(mc.level);
                if (m == null) {
                    return false;
                }
                m.load(s.mobTag);
            } catch (Exception ex) {
                return false;
            }
            MOBS.put(p.getUUID(), m);
        }
        try {
            m.setPos(p.getX(), p.getY(), p.getZ());
            m.xRot = p.xRot;
            m.xRotO = p.xRotO;
            m.yRot = p.yRot;
            m.yRotO = p.yRotO;
            m.setOnGround(p.isOnGround());
            m.tickCount = p.tickCount;
            if (m instanceof LivingEntity) {
                LivingEntity le = (LivingEntity) m;
                le.yBodyRot = p.yBodyRot;
                le.yBodyRotO = p.yBodyRotO;
                le.yHeadRot = p.yHeadRot;
                le.yHeadRotO = p.yHeadRotO;
                le.animationSpeed = sw.amt;
                le.animationSpeedOld = sw.amt;
                le.animationPosition = sw.phase;
            }
            mc.getEntityRenderDispatcher().render(m, 0.0D, 0.0D, 0.0D, p.yRot, pt, ms, buf, light);
            return true;
        } catch (Exception ex) {
            MOBS.remove(p.getUUID());
            return false;
        }
    }

    // ================================================================================== util

    private static float wrap(float d) {
        d %= 360.0F;
        if (d >= 180.0F) d -= 360.0F;
        if (d < -180.0F) d += 360.0F;
        return d;
    }

    private static float lerpAngle(float a, float b, float t) {
        return a + wrap(b - a) * t;
    }
}
