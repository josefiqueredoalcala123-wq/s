package com.swarmskin;

import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;

public class ServerEvents {

    /** Un jugador que entra recibe el estado de todos los que ya estan transformados. */
    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayerEntity)) {
            return;
        }
        ServerPlayerEntity sp = (ServerPlayerEntity) e.getPlayer();
        for (Map.Entry<UUID, State> en : SwarmSkin.SERVER.entrySet()) {
            Net.CH.send(PacketDistributor.PLAYER.with(() -> sp), new Net.S2CState(en.getKey(), en.getValue()));
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayerEntity)) {
            return;
        }
        UUID id = e.getPlayer().getUUID();
        if (SwarmSkin.SERVER.remove(id) != null) {
            Net.CH.send(PacketDistributor.ALL.noArg(), new Net.S2CState(id, new State()));
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent e) {
        if (e.getEntityLiving() instanceof ServerPlayerEntity) {
            ServerPlayerEntity p = (ServerPlayerEntity) e.getEntityLiving();
            State s = SwarmSkin.SERVER.get(p.getUUID());
            if (s != null && s.form != State.HUMAN) {
                ServerLogic.setForm(p, State.HUMAN);
            }
        }
    }

    /** Con el poder activo el dano de caida se reduce a la mitad. */
    @SubscribeEvent
    public void onFall(LivingFallEvent e) {
        if (e.getEntityLiving() instanceof ServerPlayerEntity) {
            State s = SwarmSkin.SERVER.get(e.getEntityLiving().getUUID());
            if (s != null && s.form != State.HUMAN) {
                e.setDamageMultiplier(e.getDamageMultiplier() * 0.5F);
            }
        }
    }

    /** ... y una caida nunca te mata: siempre te queda medio corazon. */
    @SubscribeEvent
    public void onDamage(LivingDamageEvent e) {
        if (e.getEntityLiving() instanceof ServerPlayerEntity && e.getSource() == DamageSource.FALL) {
            State s = SwarmSkin.SERVER.get(e.getEntityLiving().getUUID());
            if (s != null && s.form != State.HUMAN) {
                float hp = e.getEntityLiving().getHealth();
                if (e.getAmount() >= hp) {
                    e.setAmount(Math.max(0.0F, hp - 1.0F));
                }
            }
        }
    }

    /** El slime trepador no acumula distancia de caida. */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.side != LogicalSide.SERVER) {
            return;
        }
        State s = SwarmSkin.SERVER.get(e.player.getUUID());
        if (s != null && s.form == State.CLIMB) {
            e.player.fallDistance = 0.0F;
        }
    }
}
