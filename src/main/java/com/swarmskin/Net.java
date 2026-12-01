package com.swarmskin;

import com.swarmskin.client.ClientHandlers;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.simple.SimpleChannel;

import java.util.UUID;
import java.util.function.Supplier;

public class Net {
    private static final String PROTO = "1";

    /** acceptMissingOr: el mod tambien funciona solo en el cliente (servidor vanilla) o solo en el servidor. */
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SwarmSkin.MODID, "main"),
            () -> PROTO,
            NetworkRegistry.acceptMissingOr(PROTO),
            NetworkRegistry.acceptMissingOr(PROTO));

    public static void register() {
        int id = 0;
        CH.registerMessage(id++, C2SAction.class, C2SAction::write, C2SAction::new, C2SAction::handle);
        CH.registerMessage(id++, C2SMorph.class, C2SMorph::write, C2SMorph::new, C2SMorph::handle);
        CH.registerMessage(id++, S2CState.class, S2CState::write, S2CState::new, S2CState::handle);
        CH.registerMessage(id++, S2CEffect.class, S2CEffect::write, S2CEffect::new, S2CEffect::handle);
    }

    // ------------------------------------------------------------------ cliente -> servidor

    public static class C2SAction {
        public static final int POWER = 0, BLOCK = 1, CLIMB = 2, TRANSFER = 3, SQUEEZE = 4;

        public final int action;
        public final double x, y, z;

        public C2SAction(int action, double x, double y, double z) {
            this.action = action;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public C2SAction(PacketBuffer b) {
            this.action = b.readByte();
            this.x = b.readDouble();
            this.y = b.readDouble();
            this.z = b.readDouble();
        }

        public void write(PacketBuffer b) {
            b.writeByte(action);
            b.writeDouble(x);
            b.writeDouble(y);
            b.writeDouble(z);
        }

        public void handle(Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> {
                ServerPlayerEntity p = ctx.getSender();
                if (p != null) {
                    ServerLogic.action(p, this);
                }
            });
            ctx.setPacketHandled(true);
        }
    }

    public static class C2SMorph {
        public final int entityId;

        public C2SMorph(int entityId) {
            this.entityId = entityId;
        }

        public C2SMorph(PacketBuffer b) {
            this.entityId = b.readInt();
        }

        public void write(PacketBuffer b) {
            b.writeInt(entityId);
        }

        public void handle(Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> {
                ServerPlayerEntity p = ctx.getSender();
                if (p != null) {
                    ServerLogic.morph(p, entityId);
                }
            });
            ctx.setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ servidor -> cliente

    public static class S2CState {
        public final UUID id;
        public final int form, blockId;
        public final String mobId;
        public final CompoundNBT tag;

        public S2CState(UUID id, State s) {
            this.id = id;
            this.form = s.form;
            this.blockId = s.blockId;
            this.mobId = s.mobId;
            this.tag = s.mobTag;
        }

        public S2CState(PacketBuffer b) {
            this.id = b.readUUID();
            this.form = b.readByte();
            this.blockId = b.readInt();
            this.mobId = b.readUtf(256);
            CompoundNBT t = b.readNbt();
            this.tag = t == null ? new CompoundNBT() : t;
        }

        public void write(PacketBuffer b) {
            b.writeUUID(id);
            b.writeByte(form);
            b.writeInt(blockId);
            b.writeUtf(mobId);
            b.writeNbt(tag);
        }

        public void handle(Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandlers.onState(this)));
            ctx.setPacketHandled(true);
        }
    }

    /** Efecto visual: los voxeles salen volando desde (fx,fy,fz) hasta el jugador que ya esta en (tx,ty,tz). */
    public static class S2CEffect {
        public final UUID id;
        public final double fx, fy, fz, tx, ty, tz;

        public S2CEffect(UUID id, double fx, double fy, double fz, double tx, double ty, double tz) {
            this.id = id;
            this.fx = fx;
            this.fy = fy;
            this.fz = fz;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
        }

        public S2CEffect(PacketBuffer b) {
            this.id = b.readUUID();
            this.fx = b.readDouble();
            this.fy = b.readDouble();
            this.fz = b.readDouble();
            this.tx = b.readDouble();
            this.ty = b.readDouble();
            this.tz = b.readDouble();
        }

        public void write(PacketBuffer b) {
            b.writeUUID(id);
            b.writeDouble(fx);
            b.writeDouble(fy);
            b.writeDouble(fz);
            b.writeDouble(tx);
            b.writeDouble(ty);
            b.writeDouble(tz);
        }

        public void handle(Supplier<NetworkEvent.Context> sup) {
            NetworkEvent.Context ctx = sup.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandlers.onEffect(this)));
            ctx.setPacketHandled(true);
        }
    }
}
