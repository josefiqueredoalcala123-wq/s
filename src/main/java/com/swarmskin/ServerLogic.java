package com.swarmskin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Pose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.Direction;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.shapes.VoxelShape;
import net.minecraft.world.World;
import net.minecraftforge.fml.network.PacketDistributor;

public class ServerLogic {

    public static State st(ServerPlayerEntity p) {
        return SwarmSkin.SERVER.computeIfAbsent(p.getUUID(), k -> new State());
    }

    public static void set(ServerPlayerEntity p, int form, int blockId, String mobId, CompoundNBT tag) {
        State s = st(p);
        s.form = form;
        s.blockId = blockId;
        s.mobId = mobId;
        s.mobTag = tag;
        p.refreshDimensions();
        Net.CH.send(PacketDistributor.ALL.noArg(), new Net.S2CState(p.getUUID(), s));
    }

    public static void setForm(ServerPlayerEntity p, int form) {
        set(p, form, 0, "", new CompoundNBT());
    }

    public static void action(ServerPlayerEntity p, Net.C2SAction a) {
        State s = st(p);
        switch (a.action) {
            case Net.C2SAction.POWER:
                if (s.form == State.HUMAN) {
                    setForm(p, State.SWARM);
                } else if (s.form == State.SWARM) {
                    setForm(p, State.HUMAN);
                } else {
                    setForm(p, State.SWARM); // desde bloque / mob / slime se vuelve al enjambre
                }
                break;

            case Net.C2SAction.BLOCK:
                if (s.form == State.BLOCK) {
                    setForm(p, State.SWARM);
                } else if (s.form == State.SWARM && p.getMainHandItem().getItem() instanceof BlockItem) {
                    Block b = ((BlockItem) p.getMainHandItem().getItem()).getBlock();
                    p.connection.teleport(Math.floor(p.getX()) + 0.5D, p.getY(), Math.floor(p.getZ()) + 0.5D, p.yRot, p.xRot);
                    set(p, State.BLOCK, Block.getId(b.defaultBlockState()), "", new CompoundNBT());
                }
                break;

            case Net.C2SAction.CLIMB:
                if (s.form == State.SWARM) {
                    setForm(p, State.CLIMB);
                } else if (s.form == State.CLIMB) {
                    setForm(p, State.SWARM);
                }
                break;

            case Net.C2SAction.TRANSFER:
                transfer(p, s, a.x, a.y, a.z);
                break;

            case Net.C2SAction.SQUEEZE:
                squeeze(p, s, (int) a.x);
                break;

            default:
                break;
        }
    }

    // ------------------------------------------------------------------ transferencia (J)

    private static void transfer(ServerPlayerEntity p, State s, double x, double y, double z) {
        if (s.form != State.SWARM || p.getPose() != Pose.STANDING) {
            return;
        }
        if (Double.isNaN(x) || Double.isNaN(y) || Double.isNaN(z)) {
            return;
        }
        if (p.distanceToSqr(x, y, z) > 52.0D * 52.0D) {
            return;
        }
        BlockPos bp = new BlockPos(x, y, z);
        if (!p.level.hasChunkAt(bp) || !p.level.getWorldBorder().isWithinBounds(bp)) {
            return;
        }
        AxisAlignedBB bb = p.getBoundingBox().move(x - p.getX(), y - p.getY(), z - p.getZ());
        if (!p.level.noCollision(p, bb)) {
            return;
        }
        effect(p, p.getX(), p.getY(), p.getZ(), x, y, z);
        p.connection.teleport(x, y, z, p.yRot, p.xRot);
        p.fallDistance = 0.0F;
    }

    // ------------------------------------------------------------------ atravesar bloques finos

    private static void squeeze(ServerPlayerEntity p, State s, int dirIdx) {
        if (s.form != State.SWARM) {
            return;
        }
        Direction d = Direction.from2DDataValue(dirIdx & 3);
        World w = p.level;
        BlockPos feet = p.blockPosition();
        int cells = p.getPose() == Pose.STANDING ? 2 : 1;
        boolean thin = false;
        for (int k = 0; k < cells; k++) {
            BlockPos bp = feet.above(k).relative(d);
            BlockState bs = w.getBlockState(bp);
            VoxelShape sh = bs.getCollisionShape(w, bp);
            if (sh.isEmpty()) {
                continue;
            }
            if (Block.isShapeFullBlock(sh)) {
                return; // los bloques completos paran el paso
            }
            thin = true;
        }
        if (!thin) {
            return;
        }
        double dx = d.getStepX();
        double dz = d.getStepZ();
        AxisAlignedBB bb = p.getBoundingBox();
        for (double k = 1.0D; k <= 2.61D; k += 0.2D) {
            if (w.noCollision(p, bb.move(dx * k, 0.0D, dz * k))) {
                double nx = p.getX() + dx * k;
                double nz = p.getZ() + dz * k;
                effect(p, p.getX(), p.getY(), p.getZ(), nx, p.getY(), nz);
                p.connection.teleport(nx, p.getY(), nz, p.yRot, p.xRot);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ disfraz de mob

    public static void morph(ServerPlayerEntity p, int entityId) {
        State s = st(p);
        if (s.form == State.HUMAN) {
            return;
        }
        Entity e = p.level.getEntity(entityId);
        if (!(e instanceof LivingEntity) || e instanceof PlayerEntity || e.getType() == EntityType.ENDER_DRAGON) {
            return;
        }
        if (p.distanceToSqr(e) > 36.0D) {
            return;
        }
        ResourceLocation rl = e.getType().getRegistryName();
        if (rl == null) {
            return;
        }
        set(p, State.MOB, 0, rl.toString(), State.snapshot(e));
    }

    // ------------------------------------------------------------------ util

    private static void effect(ServerPlayerEntity p, double fx, double fy, double fz, double tx, double ty, double tz) {
        Net.CH.send(PacketDistributor.ALL.noArg(), new Net.S2CEffect(p.getUUID(), fx, fy, fz, tx, ty, tz));
    }
}
